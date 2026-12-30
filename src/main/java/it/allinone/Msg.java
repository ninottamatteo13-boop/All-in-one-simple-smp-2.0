package it.allinone;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.*;

public final class Msg implements CommandExecutor, Listener {
    private static final TextColor CHIARO = TextColor.color(0xFFC073);
    private final Map<UUID, UUID> last = new HashMap<>();
    private final AllInOne plugin;

    Msg(AllInOne plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;
        boolean reply = command.getName().equals("r");
        if (args.length < (reply ? 1 : 2)) {
            player.sendMessage(AllInOne.error(reply ? "Uso: /r <testo>" : "Uso: /msg <giocatore> <testo>"));
            return true;
        }
        Player target;
        if (reply) {
            UUID id = last.get(player.getUniqueId());
            target = id == null ? null : Bukkit.getPlayer(id);
        } else {
            target = Bukkit.getPlayerExact(args[0]);
        }
        if (target == null || !player.canSee(target)) {
            player.sendMessage(AllInOne.error("Giocatore non trovato."));
            return true;
        }
        if (!plugin.settings().on(target, Settings.Opt.MSG)) {
            player.sendMessage(AllInOne.error(target.getName() + " ha i messaggi privati disattivati."));
            return true;
        }
        String text = String.join(" ", Arrays.copyOfRange(args, reply ? 0 : 1, args.length));
        player.sendMessage(format("Tu", target.getName(), text, target.getName()));
        target.sendMessage(format(player.getName(), "Tu", text, player.getName()));
        plugin.settings().sound(target, target.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.4f);
        last.put(player.getUniqueId(), target.getUniqueId());
        last.put(target.getUniqueId(), player.getUniqueId());
        return true;
    }

    /** ✉ MSG | Mario ➜ Tu » testo  (clicca per rispondere) */
    private Component format(String from, String to, String text, String replyTo) {
        return Component.text("✉ MSG ", AllInOne.ARANCIONE, TextDecoration.BOLD)
                .append(plain("| ", NamedTextColor.DARK_GRAY))
                .append(plain(from, CHIARO))
                .append(plain(" ➜ ", AllInOne.ARANCIONE))
                .append(plain(to, CHIARO))
                .append(plain(" » ", NamedTextColor.DARK_GRAY))
                .append(plain(text, NamedTextColor.WHITE))
                .clickEvent(ClickEvent.suggestCommand("/msg " + replyTo + " "));
    }

    private Component plain(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.BOLD, false);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        last.remove(event.getPlayer().getUniqueId());
    }
}
