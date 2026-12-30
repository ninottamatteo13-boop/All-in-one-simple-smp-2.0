package it.allinone;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.util.List;

/** Menu in stile Donut SMP: dialoghi nativi di Minecraft con pulsanti e icone. */
public final class Ui {
    private Ui() {}

    /** Icona di un oggetto vanilla + testo. */
    public static Component label(String item, String text, TextColor color) {
        return Component.object(ObjectContents.sprite(
                        Key.key("minecraft:items"), Key.key("minecraft:item/" + item)))
                .color(NamedTextColor.WHITE)
                .append(Component.text(" " + text, color));
    }

    public static ActionButton button(Component label, String tooltip, int width, Runnable action) {
        DialogAction click = action == null ? null : DialogAction.customClick(
                (view, audience) -> Bukkit.getScheduler().runTask(
                        JavaPlugin.getPlugin(AllInOne.class), action),
                ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(5)).build());
        return ActionButton.builder(label)
                .tooltip(tooltip == null ? null : Component.text(tooltip, NamedTextColor.GRAY))
                .width(width)
                .action(click)
                .build();
    }

    public static void show(Player player, String title, String text, int columns,
                            List<ActionButton> buttons, ActionButton exit) {
        DialogBase base = DialogBase.builder(Component.text(title, AllInOne.ARANCIONE))
                .body(text == null ? List.of()
                        : List.of(DialogBody.plainMessage(Component.text(text, NamedTextColor.GRAY))))
                .build();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(buttons).columns(columns).exitAction(exit).build()));
        player.showDialog(dialog);
    }

    public static ActionButton close() {
        return button(Component.text("Chiudi"), null, 200, null);
    }
}
