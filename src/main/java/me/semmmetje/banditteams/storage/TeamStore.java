package me.semmmetje.banditteams.storage;

import me.semmmetje.banditteams.BanditTeams;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;

/**
 * Owns the teams.yml data file and is the only class allowed to mutate team state.
 * All public operations are synchronized and save a consistent snapshot.
 */
public final class TeamStore {
    private final BanditTeams plugin;
    private final File file;
    private final Map<String, Team> teams = new LinkedHashMap<>();

    public TeamStore(BanditTeams plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "teams.yml");
        load();
    }

    public synchronized void load() {
        teams.clear();
        if (!file.exists()) return;

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("teams");
        if (root == null) return;

        Set<UUID> claimedMembers = new HashSet<>();
        for (String key : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(key);
            if (section == null) continue;
            try {
                String name = section.getString("name", key);
                UUID leader = UUID.fromString(Objects.requireNonNull(section.getString("leader"), "Missing leader"));
                LinkedHashSet<UUID> members = new LinkedHashSet<>();
                for (String raw : section.getStringList("members")) members.add(UUID.fromString(raw));
                members.add(leader);

                members.removeIf(uuid -> claimedMembers.contains(uuid));
                if (!members.contains(leader)) {
                    plugin.getLogger().warning("Skipping team '" + name + "': its leader already belongs to another team.");
                    continue;
                }
                claimedMembers.addAll(members);

                Team team = new Team(name, leader, members,
                        section.getBoolean("join-requests-enabled", true),
                        section.getBoolean("team-chat-enabled", true),
                        section.getLocation("home"),
                        section.getBoolean("friendly-fire-enabled", false));
                String normalized = normalize(name);
                if (teams.putIfAbsent(normalized, team) != null) {
                    plugin.getLogger().warning("Skipping duplicate team name '" + name + "'.");
                }
            } catch (Exception exception) {
                plugin.getLogger().warning("Skipping invalid team '" + key + "': " + exception.getMessage());
            }
        }
    }

    public synchronized Collection<Team> allTeams() {
        return List.copyOf(teams.values());
    }

    public synchronized Team find(String name) {
        return name == null ? null : teams.get(normalize(name));
    }

    public synchronized Team teamOf(UUID player) {
        if (player == null) return null;
        return teams.values().stream().filter(team -> team.members().contains(player)).findFirst().orElse(null);
    }

    public synchronized boolean nameTaken(String name) {
        return name != null && teams.containsKey(normalize(name));
    }

    public synchronized Team create(String name, UUID leader) {
        if (name == null || leader == null || nameTaken(name) || teamOf(leader) != null) return null;
        Team team = new Team(name, leader, Set.of(leader), true, true, null, false);
        teams.put(normalize(name), team);
        save();
        return team;
    }

    public synchronized boolean addMember(Team team, UUID player, int maximum) {
        Team current = current(team);
        if (current == null || player == null || maximum < 1 || current.members().size() >= maximum || teamOf(player) != null) return false;
        LinkedHashSet<UUID> members = new LinkedHashSet<>(current.members());
        members.add(player);
        teams.put(normalize(current.name()), current.withMembers(members));
        save();
        return true;
    }

    public synchronized boolean removeMember(Team team, UUID player) {
        Team current = current(team);
        if (current == null || player == null || player.equals(current.leader()) || !current.members().contains(player)) return false;
        LinkedHashSet<UUID> members = new LinkedHashSet<>(current.members());
        members.remove(player);
        teams.put(normalize(current.name()), current.withMembers(members));
        save();
        return true;
    }

    public synchronized boolean disband(Team team) {
        Team current = current(team);
        if (current == null) return false;
        teams.remove(normalize(current.name()));
        save();
        return true;
    }

    public synchronized boolean sameTeam(UUID first, UUID second) {
        Team team = teamOf(first);
        return team != null && team.members().contains(second);
    }

    public synchronized boolean setJoinRequests(Team team, boolean enabled) {
        return update(team, current -> current.withJoinRequests(enabled));
    }

    public synchronized boolean setTeamChat(Team team, boolean enabled) {
        return update(team, current -> current.withTeamChat(enabled));
    }

    public synchronized boolean setFriendlyFire(Team team, boolean enabled) {
        return update(team, current -> current.withFriendlyFire(enabled));
    }

    public synchronized boolean setHome(Team team, Location home) {
        return update(team, current -> current.withHome(home));
    }

    private boolean update(Team team, java.util.function.UnaryOperator<Team> operation) {
        Team current = current(team);
        if (current == null) return false;
        teams.put(normalize(current.name()), operation.apply(current));
        save();
        return true;
    }

    private Team current(Team team) {
        return team == null ? null : teams.get(normalize(team.name()));
    }

    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Team team : teams.values()) {
            String base = "teams." + normalize(team.name());
            yaml.set(base + ".name", team.name());
            yaml.set(base + ".leader", team.leader().toString());
            yaml.set(base + ".members", team.members().stream().map(UUID::toString).toList());
            yaml.set(base + ".join-requests-enabled", team.joinRequestsEnabled());
            yaml.set(base + ".team-chat-enabled", team.teamChatEnabled());
            yaml.set(base + ".friendly-fire-enabled", team.friendlyFireEnabled());
            yaml.set(base + ".home", team.home());
        }

        File temporary = new File(file.getParentFile(), file.getName() + ".tmp");
        try {
            File parent = file.getParentFile();
            if (parent != null) Files.createDirectories(parent.toPath());
            yaml.save(temporary);
            try {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicMoveUnsupported) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save teams.yml. Team changes may not survive a restart: " + exception.getMessage());
            try { Files.deleteIfExists(temporary.toPath()); } catch (IOException ignored) { }
        }
    }
}
