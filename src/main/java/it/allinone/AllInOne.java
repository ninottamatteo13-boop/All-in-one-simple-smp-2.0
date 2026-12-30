package it.allinone;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.TabCompleter;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class AllInOne extends JavaPlugin {
    public static final TextColor ARANCIONE = TextColor.color(0xFF8C00);

    private Combat combat;
    private Teleports teleports;
    private Homes homes;
    private Settings settings;
    private Teams teams;
    private Ranks ranks;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = new Settings(this);
        combat = new Combat(this);
        teleports = new Teleports(this);
        homes = new Homes(this);
        Rtp rtp = new Rtp(this);
        Tpa tpa = new Tpa(this);
        Msg msg = new Msg(this);
        Spawn spawn = new Spawn(this);
        ranks = new Ranks(this);
        teams = new Teams(this);
        Sidebar sidebar = new Sidebar(this);

        for (Listener l : new Listener[]{combat, teleports, homes, rtp, tpa, msg, teams, sidebar, settings, ranks}) {
            getServer().getPluginManager().registerEvents(l, this);
        }
        register(rtp, "rtp");
        register(spawn, "spawn");
        register(homes, "home", "sethome", "delhome");
        register(tpa, "tpa", "tpahere", "tpaccept", "tpdeny", "tpacancel");
        register(msg, "msg", "r");
        register(teams, "team", "tc");
        register(sidebar, "sb");
        register(ranks, "owner");
        register(settings, "settings", "tpauto");
    }

    @Override
    public void onDisable() {
        if (homes != null) homes.save();
        if (teams != null) teams.save();
    }

    private void register(CommandExecutor executor, String... names) {
        for (String name : names) {
            getCommand(name).setExecutor(executor);
            if (executor instanceof TabCompleter t) getCommand(name).setTabCompleter(t);
        }
    }

    public Combat combat() { return combat; }
    public Settings settings() { return settings; }
    public Ranks ranks() { return ranks; }
    public Teams teams() { return teams; }
    public Teleports teleports() { return teleports; }

    public static Component error(String text) {
        return Component.text(text, NamedTextColor.RED);
    }

    public static Component ok(String text) {
        return Component.text(text, NamedTextColor.GREEN);
    }
}
