package me.semmmetje.banditteams;

import me.semmmetje.banditteams.command.TeamCommand;
import me.semmmetje.banditteams.listener.TeamGui;
import me.semmmetje.banditteams.listener.TeamPvpListener;
import me.semmmetje.banditteams.storage.TeamStore;
import me.semmmetje.banditteams.service.TeamChatManager;
import me.semmmetje.banditteams.service.TeamInviteManager;
import me.semmmetje.banditteams.util.TeamExpansion;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class BanditTeams extends JavaPlugin {
    private TeamStore teams;
    private TeamCommand command;
    private TeamChatManager chat;
    private TeamInviteManager invites;
    private TeamGui gui;
    private TeamExpansion expansion;
    private YamlConfiguration messages;
    private Command crewCommand;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        migrateLegacyConfig();
        saveResource("guis.yml", false);
        saveResource("messages.yml", false);
        reloadPluginFiles();

        teams = new TeamStore(this);
        chat = new TeamChatManager(this);
        invites = new TeamInviteManager(this);
        command = new TeamCommand(this);
        gui = new TeamGui(this);

        registerCrewCommand();
        registerEvents();

        PluginCommand adminCommand = getCommand("banditteams");
        if (adminCommand == null) {
            getLogger().severe("The banditteams command is missing from plugin.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        adminCommand.setExecutor((sender, ignored, label, args) -> executeAdminCommand(sender, args));

        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            expansion = new TeamExpansion(this);
            expansion.register();
        }
        getLogger().info("BanditTeams enabled. Loaded " + teams.allTeams().size() + " teams.");
    }

    /**
     * Preserve settings from releases that stored these values at the config root.
     * Legacy message keys are intentionally no longer read; messages.yml is now authoritative.
     */
    private void migrateLegacyConfig() {
        boolean changed = false;
        if (!getConfig().isSet("teams.max-members") && getConfig().isSet("max-members")) {
            getConfig().set("teams.max-members", getConfig().getInt("max-members"));
            changed = true;
        }
        if (!getConfig().isSet("invites.duration-seconds") && getConfig().isSet("invite-duration-seconds")) {
            getConfig().set("invites.duration-seconds", getConfig().getLong("invite-duration-seconds"));
            changed = true;
        }
        if (!getConfig().isSet("custom-command.aliases")) {
            getConfig().set("custom-command.aliases", List.of("team", "teams"));
            changed = true;
        }
        for (String legacyPath : List.of("max-members", "invite-duration-seconds", "messages")) {
            if (getConfig().isSet(legacyPath)) {
                getConfig().set(legacyPath, null);
                changed = true;
            }
        }
        if (changed) saveConfig();
    }

    private void registerEvents() {
        getServer().getPluginManager().registerEvents(chat, this);
        getServer().getPluginManager().registerEvents(new TeamPvpListener(this), this);
        getServer().getPluginManager().registerEvents(gui, this);
    }

    private boolean executeAdminCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("banditteams.admin")) {
            command.send(sender, "no-permission", Map.of());
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            reloadPluginFiles();
            gui.reload();
            registerCrewCommand();
            command.send(sender, "reloaded", Map.of());
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("admin")) {
            return command.admin(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        command.send(sender, "reload-usage", Map.of());
        return true;
    }

    private void reloadPluginFiles() {
        File messageFile = new File(getDataFolder(), "messages.yml");
        messages = YamlConfiguration.loadConfiguration(messageFile);
    }

    private void registerCrewCommand() {
        if (crewCommand != null) {
            crewCommand.unregister(Bukkit.getCommandMap());
            crewCommand = null;
        }
        if (!getConfig().getBoolean("custom-command.enabled", true)) return;

        String configuredName = getConfig().getString("custom-command.command", "crew");
        String name = configuredName == null ? "crew" : configuredName.trim().toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z0-9_-]+")) {
            getLogger().warning("Invalid custom-command.command. Falling back to /crew.");
            name = "crew";
        }

        Object aliasesValue = getConfig().get("custom-command.aliases", List.of("team", "teams"));
        if (aliasesValue == null) aliasesValue = List.of();
        List<String> configuredAliases = aliasesValue instanceof List<?> values
                ? values.stream().map(String::valueOf).map(String::trim).filter(value -> value.matches("[a-z0-9_-]+")).map(value -> value.toLowerCase(Locale.ROOT)).toList()
                : Arrays.stream(String.valueOf(aliasesValue).split(",")).map(String::trim).filter(value -> value.matches("[a-z0-9_-]+")).map(value -> value.toLowerCase(Locale.ROOT)).toList();

        LinkedHashSet<String> aliases = new LinkedHashSet<>(List.of("team", "teams", "crew"));
        aliases.addAll(configuredAliases);
        aliases.remove(name);

        crewCommand = new Command(name, "Create and manage your crew.", "/" + name, List.copyOf(aliases)) {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                return command.onCommand(sender, this, label, args);
            }

            @Override
            public List<String> tabComplete(CommandSender sender, String alias, String[] args, org.bukkit.Location location) {
                return command.onTabComplete(sender, this, alias, args);
            }
        };
        Bukkit.getCommandMap().register(getDescription().getName().toLowerCase(Locale.ROOT), crewCommand);
    }

    @Override
    public void onDisable() {
        if (crewCommand != null) crewCommand.unregister(Bukkit.getCommandMap());
        if (expansion != null) expansion.unregister();
    }

    public YamlConfiguration messages() { return messages; }
    public TeamStore teams() { return teams; }
    public TeamCommand command() { return command; }
    public TeamChatManager chat() { return chat; }
    public TeamInviteManager invites() { return invites; }
    public TeamGui gui() { return gui; }
}
