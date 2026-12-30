package it.allinone;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class Spawn implements CommandExecutor {
    private final AllInOne plugin;

    Spawn(AllInOne plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;
        plugin.teleports().start(player, () -> {
            World world = Bukkit.getWorld(plugin.getConfig().getString("spawn.mondo", "world"));
            if (world == null) world = Bukkit.getWorlds().get(0);
            int x = plugin.getConfig().getInt("spawn.x");
            int z = plugin.getConfig().getInt("spawn.z");
            int y = plugin.getConfig().getInt("spawn.y", -1000);
            if (y == -1000) y = world.getHighestBlockYAt(x, z) + 1;
            plugin.teleports().teleport(player, new Location(world, x + 0.5, y, z + 0.5));
        });
        return true;
    }
}
