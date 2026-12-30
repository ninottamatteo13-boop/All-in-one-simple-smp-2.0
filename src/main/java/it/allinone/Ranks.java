package it.allinone;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** /owner <giocatore>: dà o toglie il rank OWNER (solo op e console). */
public final class Ranks implements TabExecutor, Listener {
    public static final Component PREFIX =
            Component.text("[OWNER] ", NamedTextColor.RED, TextDecoration.BOLD);

    private final AllInOne plugin;
    private final File file;
    private final Set<UUID> owners = ConcurrentHashMap.newKeySet();

    Ranks(AllInOne plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "ranks.yml");
        for (String id : YamlConfiguration.loadConfiguration(file).getStringList("owner")) {
            owners.add(UUID.fromString(id));
        }
    }

    public boolean isOwner(Player player) {
        return owners.contains(player.getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage(AllInOne.error("Solo un op può usare questo comando."));
            return true;
        }
        if (args.length != 1) {
            sender.sendMessage(AllInOne.error("Uso: /owner <giocatore>"));
            return true;
        }
        Player online = Bukkit.getPlayerExact(args[0]);
        OfflinePlayer target = online != null ? online : Bukkit.getOfflinePlayerIfCached(args[0]);
        if (target == null) {
            sender.sendMessage(AllInOne.error("Questo giocatore non è mai entrato nel server."));
            return true;
        }
        boolean added = !owners.remove(target.getUniqueId());
        if (added) owners.add(target.getUniqueId());
        save();
        if (online != null) plugin.teams().nametag(online);
        sender.sendMessage(AllInOne.ok(added
                ? target.getName() + " ora è OWNER."
                : "Rank OWNER tolto a " + target.getName() + "."));
        return true;
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("owner", owners.stream().map(UUID::toString).toList());
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Impossibile salvare ranks.yml: " + e.getMessage());
        }
    }

    /** HIGHEST: il rank va davanti al nome del team. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!isOwner(event.getPlayer())) return;
        var previous = event.renderer();
        event.renderer((source, displayName, message, viewer) ->
                Component.empty().append(PREFIX)
                        .append(previous.render(source, displayName, message, viewer)));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return sender.isOp() && args.length == 1 ? null : List.of();
    }
}
