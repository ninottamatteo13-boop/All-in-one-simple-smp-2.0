package it.allinone;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;

/** Scoreboard laterale YoutuberSMP. /sb la mostra o la nasconde. */
public final class Sidebar implements CommandExecutor, Listener {
    private final AllInOne plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();

    Sidebar(AllInOne plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::update), 10L, 20L);
    }

    private void update(Player player) {
        Settings settings = plugin.settings();
        if (!settings.on(player, Settings.Opt.SIDEBAR)) {
            if (boards.remove(player.getUniqueId()) != null) {
                player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
            return;
        }
        Scoreboard board = boards.computeIfAbsent(player.getUniqueId(),
                id -> Bukkit.getScoreboardManager().getNewScoreboard());
        Objective objective = board.getObjective("aio_side");
        if (objective == null) {
            String title = plugin.getConfig().getString("scoreboard.titolo", "YoutuberSMP");
            objective = board.registerNewObjective("aio_side", Criteria.DUMMY,
                    Component.text(title, NamedTextColor.RED, TextDecoration.BOLD));
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            objective.numberFormat(NumberFormat.blank()); // niente numeri rossi a destra
        }

        long minutes = player.getStatistic(Statistic.PLAY_ONE_MINUTE) / 1200L;
        String time = (minutes / 1440 > 0 ? minutes / 1440 + "g " : "")
                + (minutes / 60) % 24 + "h " + minutes % 60 + "m";

        line(objective, 8, separator());
        line(objective, 7, row("☻ ", NamedTextColor.YELLOW, "", player.getName()));
        line(objective, 6, Component.empty());
        if (settings.on(player, Settings.Opt.SB_KILL)) {
            line(objective, 5, row("⚔ ", NamedTextColor.GREEN, "Kill: ",
                String.valueOf(player.getStatistic(Statistic.PLAYER_KILLS))));
        } else {
            objective.getScore("riga5").resetScore();
        }
        if (settings.on(player, Settings.Opt.SB_MORTI)) {
            line(objective, 4, row("☠ ", NamedTextColor.RED, "Morti: ",
                String.valueOf(player.getStatistic(Statistic.DEATHS))));
        } else {
            objective.getScore("riga4").resetScore();
        }
        line(objective, 3, Component.empty());
        if (settings.on(player, Settings.Opt.SB_PLAYTIME)) {
            line(objective, 2, row("⌛ ", AllInOne.ARANCIONE, "Playtime: ", time));
        } else {
            objective.getScore("riga2").resetScore();
        }
        line(objective, 1, separator());

        copyNametags(board);
        if (player.getScoreboard() != board) player.setScoreboard(board);
    }

    private Component separator() {
        return Component.text("                      ", NamedTextColor.DARK_GRAY, TextDecoration.STRIKETHROUGH);
    }

    private Component row(String symbol, TextColor color, String label, String value) {
        return Component.text(symbol, color)
                .append(Component.text(label, NamedTextColor.GRAY))
                .append(Component.text(value, NamedTextColor.WHITE));
    }

    private void line(Objective objective, int position, Component text) {
        Score score = objective.getScore("riga" + position);
        score.setScore(position);
        score.customName(text);
    }

    /** Ogni giocatore ha una scoreboard sua: copio i nomi dei team sopra la testa. */
    private void copyNametags(Scoreboard board) {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team copy : new ArrayList<>(board.getTeams())) {
            if (main.getTeam(copy.getName()) == null) copy.unregister();
        }
        for (Team source : main.getTeams()) {
            Team copy = board.getTeam(source.getName());
            if (copy == null) copy = board.registerNewTeam(source.getName());
            copy.prefix(source.prefix());
            copy.suffix(source.suffix());
            if (source.hasColor()) copy.color((NamedTextColor) source.color());
            for (String entry : new ArrayList<>(copy.getEntries())) {
                if (!source.hasEntry(entry)) copy.removeEntry(entry);
            }
            for (String entry : source.getEntries()) {
                if (!copy.hasEntry(entry)) copy.addEntry(entry);
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;
        plugin.settings().toggle(player, Settings.Opt.SIDEBAR);
        update(player);
        player.sendMessage(AllInOne.ok(plugin.settings().on(player, Settings.Opt.SIDEBAR)
                ? "Scoreboard attivata." : "Scoreboard nascosta."));
        return true;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        boards.remove(event.getPlayer().getUniqueId());
    }
}
