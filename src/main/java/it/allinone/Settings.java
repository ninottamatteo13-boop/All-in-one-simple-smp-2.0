package it.allinone;

import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import com.destroystokyo.paper.event.entity.PhantomPreSpawnEvent;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** /settings: ogni giocatore accende e spegne le proprie opzioni. */
public final class Settings implements CommandExecutor, Listener {
    public enum Category {
        CHAT("writable_book", "Chat"),
        NOTIFICHE("bell", "Notifiche"),
        TELETRASPORTO("ender_pearl", "Teletrasporto"),
        GAMEPLAY("diamond_sword", "Gameplay"),
        SCOREBOARD("map", "Scoreboard");

        final String icon, title;

        Category(String icon, String title) {
            this.icon = icon;
            this.title = title;
        }
    }

    public enum Opt {
        CHAT_PUBBLICA(Category.CHAT, "paper", "Chat pubblica", "Vedi i messaggi degli altri in chat", true),
        MSG(Category.CHAT, "writable_book", "Messaggi privati", "Ricevi /msg e /r", true),
        ENTRATE(Category.NOTIFICHE, "name_tag", "Entrate e uscite", "Avvisi quando qualcuno entra o esce", true),
        MORTI(Category.NOTIFICHE, "bone", "Messaggi di morte", "Vedi chi muore", true),
        SUONI(Category.NOTIFICHE, "bell", "Suoni", "Suoni di messaggi e teletrasporti", true),
        TPA(Category.TELETRASPORTO, "ender_pearl", "Richieste TPA", "Chi vuole venire da te", true),
        TPAHERE(Category.TELETRASPORTO, "feather", "Richieste TPAHere", "Chi ti vuole portare da sé", true),
        TPAUTO(Category.TELETRASPORTO, "clock_00", "TPAuto", "Accetta da solo le richieste /tpa", false),
        CONFERMA(Category.TELETRASPORTO, "compass_00", "Menu di conferma", "Chiede conferma prima di un TPA", true),
        MOB(Category.GAMEPLAY, "rotten_flesh", "Mob ostili vicini", "Mob che nascono intorno a te", true),
        PHANTOM(Category.GAMEPLAY, "phantom_membrane", "Phantom", "Phantom che nascono per te", true),
        SIDEBAR(Category.SCOREBOARD, "map", "Scoreboard", "Mostra la tabella a destra", true),
        SB_KILL(Category.SCOREBOARD, "diamond_sword", "Riga kill", "Mostra le tue kill", true),
        SB_MORTI(Category.SCOREBOARD, "bone", "Riga morti", "Mostra le tue morti", true),
        SB_PLAYTIME(Category.SCOREBOARD, "clock_00", "Riga playtime", "Mostra il tempo di gioco", true);

        final Category category;
        final String icon, title, help;
        final boolean initial;

        Opt(Category category, String icon, String title, String help, boolean initial) {
            this.category = category;
            this.icon = icon;
            this.title = title;
            this.help = help;
            this.initial = initial;
        }
    }

    private final AllInOne plugin;
    private final File file;
    /** Solo le opzioni diverse dal valore iniziale. Letto anche dal thread della chat. */
    private final Map<UUID, Set<Opt>> changed = new ConcurrentHashMap<>();

    Settings(AllInOne plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "settings.yml");
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        for (String id : yml.getKeys(false)) {
            Set<Opt> set = ConcurrentHashMap.newKeySet();
            for (String name : yml.getStringList(id)) {
                for (Opt opt : Opt.values()) if (opt.name().equals(name)) set.add(opt);
            }
            changed.put(UUID.fromString(id), set);
        }
    }

    public boolean on(Player player, Opt opt) {
        Set<Opt> set = changed.get(player.getUniqueId());
        return opt.initial != (set != null && set.contains(opt));
    }

    public void toggle(Player player, Opt opt) {
        Set<Opt> set = changed.computeIfAbsent(player.getUniqueId(), id -> ConcurrentHashMap.newKeySet());
        if (!set.remove(opt)) set.add(opt);
        save();
    }

    public void sound(Player player, Location at, Sound sound, float pitch) {
        if (on(player, Opt.SUONI)) player.playSound(at, sound, 0.8f, pitch);
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        changed.forEach((id, set) -> yml.set(id.toString(), set.stream().map(Enum::name).toList()));
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Impossibile salvare settings.yml: " + e.getMessage());
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;
        if (command.getName().equals("tpauto")) {
            toggle(player, Opt.TPAUTO);
            player.sendMessage(AllInOne.ok("TPAuto " + (on(player, Opt.TPAUTO) ? "attivato." : "disattivato.")));
        } else {
            openMain(player);
        }
        return true;
    }

    private void openMain(Player player) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Category c : Category.values()) {
            buttons.add(Ui.button(Ui.label(c.icon, c.title, NamedTextColor.WHITE), null, 160,
                    () -> openCategory(player, c)));
        }
        Ui.show(player, "Impostazioni", "Scegli una categoria", 2, buttons, Ui.close());
    }

    private void openCategory(Player player, Category category) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Opt opt : Opt.values()) {
            if (opt.category != category) continue;
            boolean on = on(player, opt);
            Component text = Ui.label(opt.icon, opt.title + ": ", NamedTextColor.WHITE)
                    .append(Component.text(on ? "ON" : "OFF", on ? NamedTextColor.GREEN : NamedTextColor.RED));
            buttons.add(Ui.button(text, opt.help, 200, () -> {
                toggle(player, opt);
                openCategory(player, category);
            }));
        }
        Ui.show(player, category.title, "Clicca per cambiare", 1, buttons,
                Ui.button(Component.text("Indietro"), null, 200, () -> openMain(player)));
    }

    // ---------- effetti delle opzioni ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        event.viewers().removeIf(viewer -> viewer instanceof Player p
                && !p.equals(event.getPlayer()) && !on(p, Opt.CHAT_PUBBLICA));
    }

    private void announce(Component message, Opt opt) {
        if (message == null) return;
        Bukkit.getConsoleSender().sendMessage(message);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (on(player, opt)) player.sendMessage(message);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent event) {
        announce(event.joinMessage(), Opt.ENTRATE);
        event.joinMessage(null);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        announce(event.quitMessage(), Opt.ENTRATE);
        event.quitMessage(null);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        announce(event.deathMessage(), Opt.MORTI);
        event.deathMessage(null);
    }

    /** Blocca i mob solo se il giocatore più vicino li ha spenti. */
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL
                || !(event.getEntity() instanceof Enemy)) return;
        Location at = event.getLocation();
        Player nearest = null;
        double best = 96 * 96;
        for (Player player : at.getWorld().getPlayers()) {
            double distance = player.getLocation().distanceSquared(at);
            if (distance < best) {
                best = distance;
                nearest = player;
            }
        }
        if (nearest != null && !on(nearest, Opt.MOB)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPhantom(PhantomPreSpawnEvent event) {
        if (event.getSpawningEntity() instanceof Player player && !on(player, Opt.PHANTOM)) {
            event.setCancelled(true);
        }
    }
}
