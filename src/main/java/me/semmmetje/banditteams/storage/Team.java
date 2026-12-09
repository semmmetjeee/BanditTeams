package me.semmmetje.banditteams.storage;

import org.bukkit.Location;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable snapshot of a team. Member collections and locations are copied
 * so callers cannot accidentally mutate persisted team state.
 */
public final class Team {
    private final String name;
    private final UUID leader;
    private final Set<UUID> members;
    private final boolean joinRequestsEnabled;
    private final boolean teamChatEnabled;
    private final Location home;
    private final boolean friendlyFireEnabled;

    public Team(String name, UUID leader, Set<UUID> members, boolean joinRequestsEnabled,
                boolean teamChatEnabled, Location home, boolean friendlyFireEnabled) {
        this.name = name;
        this.leader = leader;
        LinkedHashSet<UUID> copy = new LinkedHashSet<>(members);
        if (leader != null) copy.add(leader);
        this.members = Collections.unmodifiableSet(copy);
        this.joinRequestsEnabled = joinRequestsEnabled;
        this.teamChatEnabled = teamChatEnabled;
        this.home = home == null ? null : home.clone();
        this.friendlyFireEnabled = friendlyFireEnabled;
    }

    public String name() { return name; }
    public UUID leader() { return leader; }
    public Set<UUID> members() { return members; }
    public boolean joinRequestsEnabled() { return joinRequestsEnabled; }
    public boolean teamChatEnabled() { return teamChatEnabled; }
    public Location home() { return home == null ? null : home.clone(); }
    public boolean friendlyFireEnabled() { return friendlyFireEnabled; }

    public Team withMembers(Set<UUID> value) {
        return new Team(name, leader, value, joinRequestsEnabled, teamChatEnabled, home, friendlyFireEnabled);
    }
    public Team withJoinRequests(boolean value) {
        return new Team(name, leader, members, value, teamChatEnabled, home, friendlyFireEnabled);
    }
    public Team withTeamChat(boolean value) {
        return new Team(name, leader, members, joinRequestsEnabled, value, home, friendlyFireEnabled);
    }
    public Team withFriendlyFire(boolean value) {
        return new Team(name, leader, members, joinRequestsEnabled, teamChatEnabled, home, value);
    }
    public Team withHome(Location value) {
        return new Team(name, leader, members, joinRequestsEnabled, teamChatEnabled, value, friendlyFireEnabled);
    }
}
