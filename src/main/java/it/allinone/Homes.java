package it.allinone;

import io.papermc.paper.registry.data.dialog.ActionButton;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class Homes implements CommandExecutor, Listener {
    private final AllInOne plugin;
    private final File file;
    private final YamlConfiguration data;

    Homes(AllInOne plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "homes.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    void save() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Impossibile salvare homes.yml: " + e.getMessage());
        }
    }

    private String key(Player player, int number) {
        return player.getUniqueId() + "." + number;
    }

    private Location get(Player player, int number) {
        return data.getLocation(key(player, number));
    }

    private void set(Player player, int number, Location location) {
        data.set(key(player, number), location);
        save();
        player.sendMessage(location == null
                ? AllInOne.ok("Home " + number + " cancellata.")
                : AllInOne.ok("Home " + number + " impostata!"));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;
        if (command.getName().equals("home")) {
            if (!plugin.combat().blocked(player)) open(player);
            return true;
        }
        boolean delete = command.getName().equals("delhome");
        int number = args.length == 0 ? (delete ? 0 : firstFree(player)) : parse(args[0]);
        if (number < 1 || number > 3) {
            player.sendMessage(AllInOne.error("Scegli una home da 1 a 3."));
            return true;
        }
        set(player, number, delete ? null : player.getLocation());
        return true;
    }

    private int parse(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int firstFree(Player player) {
        for (int i = 1; i <= 3; i++) if (get(player, i) == null) return i;
        return 0;
    }

    private void open(Player player) {
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            int number = i;
            Location home = get(player, i);
            if (home == null) {
                buttons.add(Ui.button(Ui.label("gray_dye", "Home " + i, NamedTextColor.GRAY),
                        "Libera: clicca per impostarla qui", 110, () -> {
                            if (plugin.combat().blocked(player)) return;
                            set(player, number, player.getLocation());
                            open(player);
                        }));
            } else {
                String world = home.getWorld() == null ? "?" : home.getWorld().getName();
                buttons.add(Ui.button(Ui.label("light_blue_dye", "Home " + i, NamedTextColor.AQUA),
                        world + "  X " + home.getBlockX() + " Y " + home.getBlockY() + " Z " + home.getBlockZ(),
                        110, () -> {
                            Location current = get(player, number);
                            if (current != null && current.getWorld() != null) {
                                plugin.teleports().start(player,
                                        () -> plugin.teleports().teleport(player, current));
                            }
                        }));
            }
        }
        for (int i = 1; i <= 3; i++) { // seconda riga: cancella
            int number = i;
            boolean exists = get(player, i) != null;
            buttons.add(Ui.button(Ui.label(exists ? "red_dye" : "gray_dye", "Elimina",
                            exists ? NamedTextColor.RED : NamedTextColor.DARK_GRAY),
                    exists ? "Cancella Home " + i : "Niente da cancellare", 110,
                    () -> {
                        if (exists) confirmDelete(player, number);
                        else open(player);
                    }));
        }
        Ui.show(player, "Le tue Home", "Clicca una home per teletrasportarti", 3, buttons, Ui.close());
    }

    private void confirmDelete(Player player, int number) {
        Ui.show(player, "Eliminare la Home " + number + "?", null, 2, List.of(
                Ui.button(Ui.label("red_dye", "Elimina", NamedTextColor.RED), null, 150, () -> {
                    set(player, number, null);
                    open(player);
                }),
                Ui.button(Component.text("Annulla"), null, 150, () -> open(player))), Ui.close());
    }
}
