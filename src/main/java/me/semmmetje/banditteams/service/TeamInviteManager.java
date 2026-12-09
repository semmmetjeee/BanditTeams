package me.semmmetje.banditteams.service;

import me.semmmetje.banditteams.BanditTeams;
import me.semmmetje.banditteams.storage.Team;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Handles expiring crew invitations and join requests. */
public final class TeamInviteManager {
    private record Invite(UUID inviter, String team, long expiresAt) { }
    private record Request(long expiresAt) { }

    private final BanditTeams plugin;
    private final Map<UUID, Invite> invitations = new HashMap<>();
    private final Map<String, Map<UUID, Request>> joinRequests = new HashMap<>();

    public TeamInviteManager(BanditTeams plugin) {
        this.plugin = plugin;
    }

    public boolean invite(Player inviter, String targetName) {
        pruneExpired();
        Team team = leaderTeam(inviter);
        if (team == null) return true;
        if (targetName == null || targetName.isBlank()) {
            send(inviter, "usage");
            return true;
        }
        if (team.members().size() >= maxMembers()) {
            send(inviter, "team-full");
            return true;
        }

        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            send(inviter, "player-not-found");
            return true;
        }
        if (plugin.teams().teamOf(target.getUniqueId()) != null) {
            send(inviter, "target-in-team");
            return true;
        }

        long expiresAt = System.currentTimeMillis() + plugin.getConfig().getLong("invites.duration-seconds", 60) * 1000L;
        invitations.put(target.getUniqueId(), new Invite(inviter.getUniqueId(), team.name(), expiresAt));
        plugin.command().send(inviter, "invited", Map.of("player", target.getName(), "team", team.name()));
        plugin.command().send(target, "invite-received", Map.of("player", inviter.getName(), "team", team.name()));
        return true;
    }

    public boolean accept(Player player, String inviterName) {
        pruneExpired();
        Invite invite = validInvite(player, inviterName);
        if (invite == null) return true;

        Team team = plugin.teams().teamOf(invite.inviter());
        if (team == null || !team.name().equalsIgnoreCase(invite.team())) {
            invitations.remove(player.getUniqueId());
            send(player, "invite-expired");
            return true;
        }
        if (plugin.teams().teamOf(player.getUniqueId()) != null) {
            send(player, "already-in-team");
            return true;
        }
        if (team.members().size() >= maxMembers() || !plugin.teams().addMember(team, player.getUniqueId(), maxMembers())) {
            send(player, "team-full");
            return true;
        }

        invitations.remove(player.getUniqueId());
        joined(player, team.name());
        return true;
    }

    public boolean deny(Player player, String inviterName) {
        pruneExpired();
        if (validInvite(player, inviterName) == null) return true;
        invitations.remove(player.getUniqueId());
        send(player, "denied");
        return true;
    }

    public boolean request(Player player, String teamName) {
        pruneExpired();
        if (teamName == null || teamName.isBlank()) {
            send(player, "usage");
            return true;
        }
        Team team = plugin.teams().find(teamName);
        if (team == null) {
            send(player, "crew-not-found");
            return true;
        }
        return requestJoin(player, team);
    }

    public boolean requestJoin(Player player, Team requestedTeam) {
        pruneExpired();
        Team team = requestedTeam == null ? null : plugin.teams().find(requestedTeam.name());
        if (team == null) {
            send(player, "crew-not-found");
            return true;
        }
        if (plugin.teams().teamOf(player.getUniqueId()) != null) {
            send(player, "already-in-team");
            return true;
        }
        if (team.members().size() >= maxMembers()) {
            send(player, "team-full");
            return true;
        }
        if (!team.joinRequestsEnabled()) {
            send(player, "join-requests-disabled");
            return true;
        }

        long expiresAt = System.currentTimeMillis() + plugin.getConfig().getLong("join-requests.duration-seconds", 60) * 1000L;
        joinRequests.computeIfAbsent(normalize(team.name()), ignored -> new HashMap<>())
                .put(player.getUniqueId(), new Request(expiresAt));
        plugin.command().send(player, "join-request-sent", Map.of("team", team.name()));

        Player leader = Bukkit.getPlayer(team.leader());
        if (leader != null) plugin.command().send(leader, "join-request-received", Map.of("player", player.getName()));
        return true;
    }

    public boolean acceptRequest(Player leader, String targetName) {
        pruneExpired();
        Team team = leaderTeam(leader);
        if (team == null) return true;
        Player target = requestPlayer(leader, team, targetName);
        if (target == null) return true;
        if (plugin.teams().teamOf(target.getUniqueId()) != null) {
            send(leader, "target-in-team");
            removeRequest(team, target.getUniqueId());
            return true;
        }
        if (team.members().size() >= maxMembers() || !plugin.teams().addMember(team, target.getUniqueId(), maxMembers())) {
            send(leader, "team-full");
            return true;
        }

        removeRequest(team, target.getUniqueId());
        plugin.command().send(leader, "request-accepted", Map.of("player", target.getName()));
        joined(target, team.name());
        return true;
    }

    public boolean denyRequest(Player leader, String targetName) {
        pruneExpired();
        Team team = leaderTeam(leader);
        if (team == null) return true;
        Player target = requestPlayer(leader, team, targetName);
        if (target == null) return true;
        removeRequest(team, target.getUniqueId());
        send(leader, "request-denied");
        return true;
    }

    public List<String> completeTeams(String prefix) {
        String search = prefix.toLowerCase(Locale.ROOT);
        return plugin.teams().allTeams().stream().map(Team::name)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(search)).toList();
    }

    public List<String> completePlayers(String prefix) {
        String search = prefix.toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(search)).toList();
    }

    private void pruneExpired() {
        long now = System.currentTimeMillis();
        invitations.entrySet().removeIf(entry -> entry.getValue().expiresAt() < now);
        joinRequests.values().forEach(pending -> pending.entrySet().removeIf(entry -> entry.getValue().expiresAt() < now));
        joinRequests.entrySet().removeIf(entry -> entry.getValue().isEmpty());
    }

    private Invite validInvite(Player player, String inviterName) {
        if (inviterName == null || inviterName.isBlank()) {
            send(player, "usage");
            return null;
        }
        Invite invite = invitations.get(player.getUniqueId());
        if (invite == null || invite.expiresAt() < System.currentTimeMillis()) {
            invitations.remove(player.getUniqueId());
            send(player, "invite-expired");
            return null;
        }

        OfflinePlayer inviter = Bukkit.getOfflinePlayer(invite.inviter());
        if (inviter.getName() == null || !inviter.getName().equalsIgnoreCase(inviterName)) {
            send(player, "invite-expired");
            return null;
        }
        return invite;
    }

    private Player requestPlayer(Player leader, Team team, String targetName) {
        if (targetName == null || targetName.isBlank()) {
            send(leader, "usage");
            return null;
        }
        Player target = Bukkit.getPlayerExact(targetName);
        Map<UUID, Request> pending = joinRequests.get(normalize(team.name()));
        Request request = target == null || pending == null ? null : pending.get(target.getUniqueId());
        if (request == null || request.expiresAt() < System.currentTimeMillis()) {
            if (target != null) removeRequest(team, target.getUniqueId());
            send(leader, "no-join-request");
            return null;
        }
        return target;
    }

    private void removeRequest(Team team, UUID playerId) {
        Map<UUID, Request> pending = joinRequests.get(normalize(team.name()));
        if (pending == null) return;
        pending.remove(playerId);
        if (pending.isEmpty()) joinRequests.remove(normalize(team.name()));
    }

    private Team leaderTeam(Player player) {
        Team team = plugin.teams().teamOf(player.getUniqueId());
        if (team == null) {
            send(player, "not-in-team");
            return null;
        }
        if (!team.leader().equals(player.getUniqueId())) {
            send(player, "leader-only");
            return null;
        }
        return team;
    }

    private void joined(Player player, String teamName) {
        plugin.command().send(player, "accepted", Map.of("team", teamName));
        Team team = plugin.teams().find(teamName);
        if (team == null) return;
        for (UUID memberId : team.members()) {
            Player member = Bukkit.getPlayer(memberId);
            if (member != null && !member.equals(player)) {
                plugin.command().send(member, "member-joined", Map.of("player", player.getName()));
            }
        }
    }

    private void send(Player player, String key) {
        plugin.command().send(player, key, Map.of());
    }

    private int maxMembers() {
        return Math.max(1, plugin.getConfig().getInt("teams.max-members", 10));
    }

    private String normalize(String value) {
        return value.toLowerCase(Locale.ROOT);
    }
}
