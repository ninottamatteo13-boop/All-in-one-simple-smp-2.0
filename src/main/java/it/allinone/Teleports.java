package it.allinone;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Attesa prima del teletrasporto: si annulla se ti muovi o entri in combattimento. */
public final class Teleports implements Listener {
    private final AllInOne plugin;
    private final Map<UUID, BukkitTask> pending = new HashMap<>();

    Teleports(AllInOne plugin) {
        this.plugin = plugin;
    }

    public void start(Player player, Runnable action) {
        if (plugin.combat().blocked(player)) return;
        cancel(player, null);
        int seconds = plugin.getConfig().getInt("teletrasporto.attesa-secondi", 3);
        if (seconds <= 0) {
            action.run();
            return;
        }
        Location from = player.getLocation();
        int[] ticks = {seconds * 20};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            Location now = player.getLocation();
            if (player.isDead() || !now.getWorld().equals(from.getWorld())
                    || now.distanceSquared(from) > 0.5) {
                cancel(player, "Teletrasporto annullato: ti sei mosso!");
                return;
            }
            if (ticks[0] <= 0) {
                cancel(player, null);
                action.run();
                return;
            }
            if (ticks[0] % 20 == 0) {
                player.sendActionBar(Component.text("Teletrasporto tra ", NamedTextColor.GRAY)
                        .append(Component.text(ticks[0] / 20 + "s", AllInOne.ARANCIONE)));
                plugin.settings().sound(player, player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f);
            }
            ticks[0] -= 2;
        }, 0L, 2L);
        pending.put(player.getUniqueId(), task);
    }

    public void cancel(Player player, String reason) {
        BukkitTask task = pending.remove(player.getUniqueId());
        if (task == null) return;
        task.cancel();
        if (reason != null) player.sendMessage(AllInOne.error(reason));
    }

    public void teleport(Player player, Location location) {
        player.teleportAsync(location).thenAccept(success -> {
            if (success) {
                plugin.settings().sound(player, location, Sound.ENTITY_ENDERMAN_TELEPORT, 1f);
                player.sendMessage(AllInOne.ok("Teletrasportato!"));
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancel(event.getPlayer(), null);
    }
}
