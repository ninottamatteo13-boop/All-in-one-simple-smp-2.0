package it.allinone;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Scoreboard;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class Teams implements TabExecutor, Listener {
    private enum Role { MEMBRO, ADMIN, LEADER }

    private static final class Clan {
        volatile String name;
        final Map<UUID, Role> members = new LinkedHashMap<>();
        Location home;
        boolean friendlyFire;

        Clan(String name) {
            this.name = name;
        }
    }

    private record Invite(Clan clan, long expires) {}

    private static final List<String> SUB = List.of("create", "invite", "accept", "deny", "leave",
            "kick", "promote", "demote", "leader", "disband", "rename", "info", "list", "chat",
            "pvp", "sethome", "home", "delhome", "help");

    private final AllInOne plugin;
    private final File file;
    private final Map<String, Clan> clans = new LinkedHashMap<>();   // chiave: nome minuscolo
    private final Map<UUID, Clan> byPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Invite>> invites = new HashMap<>();
    private final Set<UUID> chatMode = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> disbandConfirm = new HashMap<>();

    Teams(AllInOne plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "teams.yml");
        load();
        Bukkit.getOnlinePlayers().forEach(this::nametag);
    }

    // ---------- salvataggio ----------

    private void load() {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        for (String key : yml.getKeys(false)) {
            ConfigurationSection s = yml.getConfigurationSection(key);
            if (s == null) continue;
            Clan clan = new Clan(s.getString("nome", key));
            clan.friendlyFire = s.getBoolean("pvp");
            clan.home = s.getLocation("home");
            ConfigurationSection members = s.getConfigurationSection("membri");
            if (members == null) continue;
            for (String id : members.getKeys(false)) {
                UUID uuid = UUID.fromString(id);
                clan.members.put(uuid, Role.valueOf(members.getString(id)));
                byPlayer.put(uuid, clan);
            }
            clans.put(key, clan);
        }
    }

    void save() {
        YamlConfiguration yml = new YamlConfiguration();
        clans.forEach((key, clan) -> {
            yml.set(key + ".nome", clan.name);
            yml.set(key + ".pvp", clan.friendlyFire);
            yml.set(key + ".home", clan.home);
            clan.members.forEach((id, role) -> yml.set(key + ".membri." + id, role.name()));
        });
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Impossibile salvare teams.yml: " + e.getMessage());
        }
    }

    // ---------- comandi ----------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;
        if (command.getName().equals("tc")) {
            if (args.length == 0) toggleChat(player);
            else teamChat(player, String.join(" ", args));
            return true;
        }
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        String arg = args.length > 1 ? args[1] : null;
        switch (sub) {
            case "create" -> create(player, arg);
            case "accept", "join" -> accept(player, arg);
            case "deny" -> deny(player, arg);
            case "list" -> list(player);
            case "info" -> info(player, arg);
            case "help" -> help(player);
            default -> {
                Clan clan = byPlayer.get(player.getUniqueId());
                if (clan == null) error(player, "Non sei in un team. Usa /team create <nome>");
                else memberCommand(player, clan, sub, arg);
            }
        }
        return true;
    }

    private void memberCommand(Player player, Clan clan, String sub, String arg) {
        Role role = clan.members.get(player.getUniqueId());
        switch (sub) {
            case "chat" -> toggleChat(player);
            case "leave" -> leave(player, clan);
            case "home" -> home(player, clan);
            case "invite" -> { if (has(player, role, Role.ADMIN)) invite(player, clan, arg); }
            case "kick" -> { if (has(player, role, Role.ADMIN)) kick(player, clan, arg); }
            case "promote" -> { if (has(player, role, Role.LEADER)) setRole(player, clan, arg, Role.ADMIN); }
            case "demote" -> { if (has(player, role, Role.LEADER)) setRole(player, clan, arg, Role.MEMBRO); }
            case "leader" -> { if (has(player, role, Role.LEADER)) setRole(player, clan, arg, Role.LEADER); }
            case "disband" -> { if (has(player, role, Role.LEADER)) disband(player, clan, arg); }
            case "rename" -> { if (has(player, role, Role.LEADER)) rename(player, clan, arg); }
            case "pvp" -> {
                if (!has(player, role, Role.ADMIN)) return;
                clan.friendlyFire = !clan.friendlyFire;
                save();
                broadcast(clan, "Fuoco amico " + (clan.friendlyFire ? "ATTIVATO" : "DISATTIVATO"));
            }
            case "sethome" -> {
                if (!has(player, role, Role.ADMIN) || plugin.combat().blocked(player)) return;
                clan.home = player.getLocation();
                save();
                broadcast(clan, player.getName() + " ha impostato la home del team.");
            }
            case "delhome" -> {
                if (!has(player, role, Role.ADMIN)) return;
                clan.home = null;
                save();
                broadcast(clan, "Home del team cancellata.");
            }
            default -> help(player);
        }
    }

    private boolean has(Player player, Role role, Role needed) {
        if (role.ordinal() >= needed.ordinal()) return true;
        error(player, "Serve il ruolo " + needed + " per farlo.");
        return false;
    }

    private boolean validName(Player player, String name) {
        int max = plugin.getConfig().getInt("team.lunghezza-nome", 16);
        if (name == null || !name.matches("[A-Za-z0-9_]{3," + max + "}")) {
            error(player, "Nome non valido: da 3 a " + max + " lettere, numeri o _");
            return false;
        }
        if (clans.containsKey(name.toLowerCase(Locale.ROOT))) {
            error(player, "Questo nome è già preso.");
            return false;
        }
        return true;
    }

    private void create(Player player, String name) {
        if (byPlayer.containsKey(player.getUniqueId())) {
            error(player, "Sei già in un team.");
            return;
        }
        if (!validName(player, name)) return;
        Clan clan = new Clan(name);
        clan.members.put(player.getUniqueId(), Role.LEADER);
        clans.put(name.toLowerCase(Locale.ROOT), clan);
        byPlayer.put(player.getUniqueId(), clan);
        save();
        nametag(player);
        player.sendMessage(AllInOne.ok("Team " + name + " creato! Invita con /team invite <giocatore>"));
    }

    private void invite(Player player, Clan clan, String name) {
        Player target = name == null ? null : Bukkit.getPlayerExact(name);
        if (target == null || !player.canSee(target)) {
            error(player, "Giocatore non trovato.");
        } else if (byPlayer.containsKey(target.getUniqueId())) {
            error(player, "È già in un team.");
        } else if (full(clan)) {
            error(player, "Il team è pieno.");
        } else {
            invites.computeIfAbsent(target.getUniqueId(), id -> new HashMap<>())
                    .put(clan.name.toLowerCase(Locale.ROOT),
                            new Invite(clan, System.currentTimeMillis() + 60_000));
            broadcast(clan, target.getName() + " è stato invitato.");
            target.sendMessage(tagged(player.getName() + " ti ha invitato nel team " + clan.name + " "));
            target.sendMessage(Component.text("[ACCETTA]", NamedTextColor.GREEN, TextDecoration.BOLD)
                    .clickEvent(ClickEvent.runCommand("/team accept " + clan.name))
                    .append(Component.text("   "))
                    .append(Component.text("[RIFIUTA]", NamedTextColor.RED, TextDecoration.BOLD)
                            .clickEvent(ClickEvent.runCommand("/team deny " + clan.name))));
        }
    }

    private boolean full(Clan clan) {
        return clan.members.size() >= plugin.getConfig().getInt("team.max-membri", 8);
    }

    private Invite takeInvite(Player player, String name) {
        Map<String, Invite> mine = invites.get(player.getUniqueId());
        if (mine != null) {
            mine.values().removeIf(i -> i.expires() < System.currentTimeMillis()
                    || !clans.containsValue(i.clan()));
            String key = name != null ? name.toLowerCase(Locale.ROOT)
                    : mine.size() == 1 ? mine.keySet().iterator().next() : null;
            Invite invite = key == null ? null : mine.remove(key);
            if (invite != null) return invite;
        }
        error(player, "Nessun invito valido (se ne hai più di uno scrivi il nome del team).");
        return null;
    }

    private void accept(Player player, String name) {
        if (byPlayer.containsKey(player.getUniqueId())) {
            error(player, "Esci prima dal tuo team.");
            return;
        }
        Invite invite = takeInvite(player, name);
        if (invite == null) return;
        Clan clan = invite.clan();
        if (full(clan)) {
            error(player, "Il team è pieno.");
            return;
        }
        clan.members.put(player.getUniqueId(), Role.MEMBRO);
        byPlayer.put(player.getUniqueId(), clan);
        save();
        nametag(player);
        broadcast(clan, player.getName() + " è entrato nel team!");
    }

    private void deny(Player player, String name) {
        if (takeInvite(player, name) != null) player.sendMessage(AllInOne.ok("Invito rifiutato."));
    }

    private UUID member(Player player, Clan clan, String name) {
        if (name != null) {
            for (UUID id : clan.members.keySet()) {
                if (name.equalsIgnoreCase(Bukkit.getOfflinePlayer(id).getName())
                        && !id.equals(player.getUniqueId())) return id;
            }
        }
        error(player, "Scrivi il nome di un altro membro del team.");
        return null;
    }

    private void kick(Player player, Clan clan, String name) {
        UUID id = member(player, clan, name);
        if (id == null) return;
        if (clan.members.get(id).ordinal() >= clan.members.get(player.getUniqueId()).ordinal()) {
            error(player, "Non puoi espellere chi ha il tuo ruolo o uno superiore.");
            return;
        }
        broadcast(clan, Bukkit.getOfflinePlayer(id).getName() + " è stato espulso.");
        remove(clan, id);
        save();
    }

    private void setRole(Player player, Clan clan, String name, Role role) {
        UUID id = member(player, clan, name);
        if (id == null) return;
        clan.members.put(id, role);
        if (role == Role.LEADER) clan.members.put(player.getUniqueId(), Role.ADMIN);
        save();
        broadcast(clan, Bukkit.getOfflinePlayer(id).getName() + " ora è " + role + ".");
    }

    private void leave(Player player, Clan clan) {
        if (clan.members.get(player.getUniqueId()) == Role.LEADER) {
            error(player, "Sei il leader: usa /team leader <nome> o /team disband");
            return;
        }
        broadcast(clan, player.getName() + " è uscito dal team.");
        remove(clan, player.getUniqueId());
        save();
    }

    private void disband(Player player, Clan clan, String confirm) {
        long now = System.currentTimeMillis();
        if (!"confirm".equalsIgnoreCase(confirm)
                || disbandConfirm.getOrDefault(player.getUniqueId(), 0L) < now) {
            disbandConfirm.put(player.getUniqueId(), now + 30_000);
            error(player, "Per sciogliere il team scrivi /team disband confirm entro 30 secondi.");
            return;
        }
        disbandConfirm.remove(player.getUniqueId());
        broadcast(clan, "Il team è stato sciolto.");
        new ArrayList<>(clan.members.keySet()).forEach(id -> remove(clan, id));
        clans.remove(clan.name.toLowerCase(Locale.ROOT));
        save();
    }

    private void rename(Player player, Clan clan, String name) {
        if (!validName(player, name)) return;
        clans.remove(clan.name.toLowerCase(Locale.ROOT));
        clan.name = name;
        clans.put(name.toLowerCase(Locale.ROOT), clan);
        save();
        online(clan).forEach(this::nametag);
        broadcast(clan, "Il team ora si chiama " + name + ".");
    }

    private void remove(Clan clan, UUID id) {
        clan.members.remove(id);
        byPlayer.remove(id);
        chatMode.remove(id);
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            plugin.teleports().cancel(player, "Teletrasporto annullato.");
            nametag(player);
        }
    }

    private void home(Player player, Clan clan) {
        if (plugin.combat().blocked(player)) return;
        if (clan.home == null || clan.home.getWorld() == null) {
            error(player, "Il team non ha una home.");
            return;
        }
        Location home = clan.home.clone();
        plugin.teleports().start(player, () -> plugin.teleports().teleport(player, home));
    }

    private void info(Player player, String name) {
        Clan clan = name == null ? byPlayer.get(player.getUniqueId())
                : clans.get(name.toLowerCase(Locale.ROOT));
        if (clan == null) {
            error(player, "Team non trovato.");
            return;
        }
        player.sendMessage(tagged("Team " + clan.name + " (" + clan.members.size() + "/"
                + plugin.getConfig().getInt("team.max-membri", 8) + ")  Fuoco amico: "
                + (clan.friendlyFire ? "sì" : "no")));
        clan.members.forEach((id, role) -> {
            OfflinePlayer member = Bukkit.getOfflinePlayer(id);
            Player online = member.getPlayer();
            boolean visible = online != null && player.canSee(online);
            player.sendMessage(Component.text(" ● ", visible ? NamedTextColor.GREEN : NamedTextColor.GRAY)
                    .append(Component.text(member.getName() + " - " + role, NamedTextColor.WHITE)));
        });
    }

    private void list(Player player) {
        player.sendMessage(tagged("Team del server: " + clans.size()));
        clans.values().stream()
                .sorted((a, b) -> b.members.size() - a.members.size())
                .limit(10)
                .forEach(c -> player.sendMessage(Component.text(" - " + c.name + " ("
                        + c.members.size() + " membri)", NamedTextColor.WHITE)));
    }

    private void help(Player player) {
        player.sendMessage(tagged("Comandi team:"));
        for (String line : new String[]{"create <nome>", "invite <giocatore>", "accept [team]",
                "deny [team]", "leave", "kick <giocatore>", "promote <giocatore>",
                "demote <giocatore>", "leader <giocatore>", "rename <nome>", "disband",
                "info [team]", "list", "chat  (o /tc <testo>)", "pvp", "sethome", "home", "delhome"}) {
            player.sendMessage(Component.text(" /team " + line, NamedTextColor.GRAY));
        }
    }

    // ---------- chat, nametag, fuoco amico ----------

    private void toggleChat(Player player) {
        if (!byPlayer.containsKey(player.getUniqueId())) {
            error(player, "Non sei in un team.");
        } else if (chatMode.remove(player.getUniqueId())) {
            player.sendMessage(AllInOne.ok("Chat del team disattivata."));
        } else {
            chatMode.add(player.getUniqueId());
            player.sendMessage(AllInOne.ok("Chat del team attivata."));
        }
    }

    private void teamChat(Player player, String text) {
        Clan clan = byPlayer.get(player.getUniqueId());
        if (clan == null) {
            error(player, "Non sei in un team.");
            return;
        }
        Component message = tagged(player.getName() + " » ")
                .append(Component.text(text, NamedTextColor.WHITE));
        online(clan).forEach(p -> p.sendMessage(message));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (chatMode.contains(player.getUniqueId())) {
            event.setCancelled(true);
            String text = PlainTextComponentSerializer.plainText().serialize(event.message());
            Bukkit.getScheduler().runTask(plugin, () -> teamChat(player, text));
            return;
        }
        Clan clan = byPlayer.get(player.getUniqueId());
        if (clan == null || !plugin.getConfig().getBoolean("team.nome-in-chat", true)) return;
        var previous = event.renderer();
        event.renderer((source, displayName, message, viewer) ->
                Component.text("[" + clan.name + "] ", AllInOne.ARANCIONE)
                        .append(previous.render(source, displayName, message, viewer)));
    }

    /** LOW: annulla il colpo prima che parta il combattimento. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        if (!(event.getDamageSource().getCausingEntity() instanceof Player attacker)) return;
        if (attacker.equals(victim)) return;
        Clan clan = byPlayer.get(victim.getUniqueId());
        if (clan != null && !clan.friendlyFire && clan == byPlayer.get(attacker.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** Rank e nome del team sopra la testa e nella lista TAB (scoreboard principale). */
    void nametag(Player player) {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        org.bukkit.scoreboard.Team old = board.getEntryTeam(player.getName());
        if (old != null && old.getName().startsWith("aio_")) {
            old.removeEntry(player.getName());
            if (old.getEntries().isEmpty()) old.unregister();
        } else if (old != null) {
            return; // gestito da un altro plugin
        }
        boolean owner = plugin.ranks().isOwner(player);
        Clan clan = plugin.getConfig().getBoolean("team.nome-sopra-testa", true)
                ? byPlayer.get(player.getUniqueId()) : null;
        if (!owner && clan == null) return;
        // ':' non è ammesso nei nomi dei team, quindi gli id non si sovrappongono
        String id = "aio_" + (owner ? "o:" : "") + (clan == null ? "" : clan.name);
        org.bukkit.scoreboard.Team team = board.getTeam(id);
        if (team == null) team = board.registerNewTeam(id);
        Component prefix = owner ? Ranks.PREFIX : Component.empty();
        if (clan != null) {
            prefix = Component.empty().append(prefix)
                    .append(Component.text("[" + clan.name + "] ", AllInOne.ARANCIONE));
        }
        team.prefix(prefix);
        if (owner) team.color(NamedTextColor.RED);
        team.addEntry(player.getName());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        nametag(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        chatMode.remove(id);
        invites.remove(id);
        disbandConfirm.remove(id);
    }

    private List<Player> online(Clan clan) {
        List<Player> list = new ArrayList<>();
        for (UUID id : clan.members.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) list.add(player);
        }
        return list;
    }

    private Component tagged(String text) {
        return Component.text("[Team] ", AllInOne.ARANCIONE, TextDecoration.BOLD)
                .append(Component.text(text, NamedTextColor.YELLOW)
                        .decoration(TextDecoration.BOLD, false));
    }

    private void broadcast(Clan clan, String text) {
        online(clan).forEach(p -> p.sendMessage(tagged(text)));
    }

    private void error(Player player, String text) {
        player.sendMessage(AllInOne.error(text));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equals("tc")) return List.of();
        if (args.length == 1) {
            return SUB.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        return args.length == 2 ? null : List.of(); // null = nomi dei giocatori
    }
}
