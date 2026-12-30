package it.allinone;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.*;

public final class Combat implements Listener {
    private static final class Tag {
        long end;
        final Set<UUID> opponents = new HashSet<>();
    }

    private final AllInOne plugin;
    private final Map<UUID, Tag> tags = new HashMap<>();

    Combat(AllInOne plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 5L);
    }

    public boolean isTagged(Player player) {
        return tags.containsKey(player.getUniqueId());
    }

    /** true (con messaggio) se il giocatore non può usare il comando. */
    public boolean blocked(Player player) {
        if (!isTagged(player)) return false;
        player.sendMessage(AllInOne.error("Non puoi farlo mentre sei in combattimento!"));
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        // Copre pugni, frecce, tridenti, TNT e cristalli
        if (!(event.getDamageSource().getCausingEntity() instanceof Player attacker)) return;
        if (attacker.equals(victim)) return;
        tag(victim, attacker);
        tag(attacker, victim);
    }

    private void tag(Player player, Player opponent) {
        Tag tag = tags.computeIfAbsent(player.getUniqueId(), id -> new Tag());
        tag.end = System.currentTimeMillis() + plugin.getConfig().getInt("combat.secondi", 20) * 1000L;
        tag.opponents.add(opponent.getUniqueId());
        plugin.teleports().cancel(player, "Teletrasporto annullato: sei in combattimento!");
        show(player, tag);
    }

    private void show(Player player, Tag tag) {
        long seconds = Math.max(1, (tag.end - System.currentTimeMillis() + 999) / 1000);
        player.sendActionBar(Component.text("Combattimento ", AllInOne.ARANCIONE)
                .append(Component.text(seconds + "s", NamedTextColor.WHITE)));
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (UUID id : new ArrayList<>(tags.keySet())) {
            Tag tag = tags.get(id);
            Player player = Bukkit.getPlayer(id);
            if (player == null || now >= tag.end) end(id);
            else show(player, tag);
        }
    }

    private void end(UUID id) {
        if (tags.remove(id) == null) return;
        Player player = Bukkit.getPlayer(id);
        if (player == null) return;
        player.sendActionBar(Component.empty());
        player.sendMessage(AllInOne.ok(plugin.getConfig().getString("combat.messaggio-fine",
                "Non sei più in combattimento")));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        UUID dead = event.getEntity().getUniqueId();
        end(dead);
        for (UUID id : new ArrayList<>(tags.keySet())) {
            Tag tag = tags.get(id);
            if (tag.opponents.remove(dead) && tag.opponents.isEmpty()) end(id);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (!isTagged(player)) return;
        boolean serverAction = Bukkit.isStopping()
                || event.getReason() == PlayerQuitEvent.QuitReason.KICKED;
        if (!serverAction && !player.isDead()) {
            player.setHealth(0); // muore subito: al rientro vede la schermata di morte
            Bukkit.broadcast(AllInOne.error(player.getName() + " è uscito durante il combattimento!"));
        }
        tags.remove(player.getUniqueId());
    }
}
