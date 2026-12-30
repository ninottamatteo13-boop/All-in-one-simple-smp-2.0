package it.allinone;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.*;

public final class Tpa implements CommandExecutor, Listener {
    private record Request(UUID from, boolean here, long expires) {}

    private final AllInOne plugin;
    /** destinatario -> (mittente -> richiesta), in ordine di arrivo */
    private final Map<UUID, LinkedHashMap<UUID, Request>> requests = new HashMap<>();

    Tpa(AllInOne plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;
        switch (command.getName()) {
            case "tpa" -> send(player, args, false, false);
            case "tpahere" -> send(player, args, true, false);
            case "tpaccept" -> answer(player, args, true, false);
            case "tpdeny" -> answer(player, args, false, false);
            case "tpacancel" -> {
                requests.values().forEach(map -> map.remove(player.getUniqueId()));
                player.sendMessage(AllInOne.ok("Richieste annullate."));
            }
        }
        return true;
    }

    private void send(Player player, String[] args, boolean here, boolean confirmed) {
        if (plugin.combat().blocked(player)) return;
        if (args.length != 1) {
            player.sendMessage(AllInOne.error("Uso: /" + (here ? "tpahere" : "tpa") + " <giocatore>"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || !player.canSee(target)) {
            player.sendMessage(AllInOne.error("Giocatore non trovato."));
            return;
        }
        if (target.equals(player)) {
            player.sendMessage(AllInOne.error("Non puoi inviare una richiesta a te stesso."));
            return;
        }
        if (!plugin.settings().on(target, here ? Settings.Opt.TPAHERE : Settings.Opt.TPA)) {
            player.sendMessage(AllInOne.error(target.getName() + " non accetta queste richieste."));
            return;
        }
        if (!confirmed && plugin.settings().on(player, Settings.Opt.CONFERMA)) {
            confirm(player, target, here, "Inviare la richiesta?",
                    () -> send(player, args, here, true), () -> {});
            return;
        }
        int seconds = plugin.getConfig().getInt("tpa.scadenza-secondi", 60);
        LinkedHashMap<UUID, Request> map =
                requests.computeIfAbsent(target.getUniqueId(), id -> new LinkedHashMap<>());
        map.remove(player.getUniqueId());
        map.put(player.getUniqueId(),
                new Request(player.getUniqueId(), here, System.currentTimeMillis() + seconds * 1000L));

        player.sendMessage(AllInOne.ok("Richiesta inviata a " + target.getName() + "."));
        // TPAuto solo per /tpa: con tpahere ti porterebbero dove vogliono
        if (!here && plugin.settings().on(target, Settings.Opt.TPAUTO)) {
            answer(target, new String[]{player.getName()}, true, true);
            return;
        }
        String text = here ? " vuole che ti teletrasporti da lui." : " vuole teletrasportarsi da te.";
        target.sendMessage(Component.text(player.getName(), AllInOne.ARANCIONE)
                .append(Component.text(text, NamedTextColor.WHITE)));
        target.sendMessage(button("[ACCETTA]", NamedTextColor.GREEN, "/tpaccept " + player.getName())
                .append(Component.text("   "))
                .append(button("[RIFIUTA]", NamedTextColor.RED, "/tpdeny " + player.getName())));
    }

    private Component button(String text, NamedTextColor color, String command) {
        return Component.text(text, color, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(Component.text(command)));
    }

    private void answer(Player player, String[] args, boolean accept, boolean confirmed) {
        LinkedHashMap<UUID, Request> map = requests.get(player.getUniqueId());
        Request request = null;
        if (map != null) {
            map.values().removeIf(r -> r.expires() < System.currentTimeMillis());
            for (Request r : map.values()) {
                Player from = Bukkit.getPlayer(r.from());
                if (args.length == 0 || (from != null && from.getName().equalsIgnoreCase(args[0]))) {
                    request = r; // senza nome: vale la più recente
                }
            }
        }
        Player other = request == null ? null : Bukkit.getPlayer(request.from());
        if (other == null) {
            player.sendMessage(AllInOne.error("Nessuna richiesta attiva."));
            return;
        }
        if (!accept) {
            map.remove(request.from());
            player.sendMessage(AllInOne.ok("Richiesta rifiutata."));
            other.sendMessage(AllInOne.error(player.getName() + " ha rifiutato la richiesta."));
            return;
        }
        if (!confirmed && plugin.settings().on(player, Settings.Opt.CONFERMA)) {
            String[] name = {other.getName()};
            confirm(player, other, request.here(), "Accettare la richiesta?",
                    () -> answer(player, name, true, true), () -> answer(player, name, false, true));
            return;
        }
        Player mover = request.here() ? player : other;
        Player destination = request.here() ? other : player;
        if (plugin.combat().isTagged(mover)) {
            player.sendMessage(AllInOne.error(mover.getName() + " è in combattimento!"));
            return;
        }
        map.remove(request.from());
        other.sendMessage(AllInOne.ok(player.getName() + " ha accettato la richiesta."));
        plugin.teleports().start(mover, () -> {
            if (destination.isOnline() && !destination.isDead()) {
                plugin.teleports().teleport(mover, destination.getLocation());
            }
        });
    }

    private void confirm(Player viewer, Player other, boolean here, String title,
                         Runnable yes, Runnable no) {
        String dimension = switch (other.getWorld().getEnvironment()) {
            case NETHER -> "Nether";
            case THE_END -> "End";
            default -> "Overworld";
        };
        String text = "Giocatore: " + other.getName() + "\nTipo: " + (here ? "TPAHere" : "TPA")
                + "\nDimensione: " + dimension;
        Ui.show(viewer, title, text, 2, List.of(
                Ui.button(Ui.label("lime_dye", "Conferma", NamedTextColor.GREEN), null, 150, yes),
                Ui.button(Ui.label("red_dye", "Annulla", NamedTextColor.RED), null, 150, no)), Ui.close());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        requests.remove(id);
        requests.values().forEach(map -> map.remove(id));
    }
}
