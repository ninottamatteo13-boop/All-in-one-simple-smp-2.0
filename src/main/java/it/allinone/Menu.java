package it.allinone;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;

/** Menu a cassa singola (27 slot). */
public final class Menu implements InventoryHolder {
    /** Posizioni 4-5-6 della riga centrale. */
    public static final int[] SLOTS = {12, 13, 14};

    public final String type;
    private final Inventory inventory;

    Menu(String type, String title) {
        this.type = type;
        this.inventory = Bukkit.createInventory(this, 27, Component.text(title));
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public static ItemStack item(Material material, String name, TextColor color, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(line(name, color));
        meta.lore(Arrays.stream(lore)
                .map(text -> line(text, TextColor.color(0xAAAAAA))).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    private static Component line(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
