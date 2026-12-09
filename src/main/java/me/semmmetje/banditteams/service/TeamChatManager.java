package me.semmmetje.banditteams.service;

import io.papermc.paper.event.player.AsyncChatEvent;
import me.semmmetje.banditteams.BanditTeams;
import me.semmmetje.banditteams.storage.Team;
import me.semmmetje.banditteams.util.Text;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Owns crew chat mode and spy preferences independently from command parsing.
 */
public final class TeamChatManager implements Listener {
    private final BanditTeams plugin;
    private final Set<UUID> chatMode = Collections.synchronizedSet(new HashSet<>());
    private final Set<UUID> spyOptOut = Collections.synchronizedSet(new HashSet<>());

    public TeamChatManager(BanditTeams plugin) {
        this.plugin = plugin;
    }

    public void toggleChat(Player player, Team team) {
        if (team == null) {
            plugin.command().send(player, "not-in-team", Map.of());
            return;
        }
        if (!team.teamChatEnabled()) {
            plugin.command().send(player, "team-chat-disabled", Map.of());
            return;
        }
        if (chatMode.remove(player.getUniqueId())) {
            plugin.command().send(player, "team-chat-toggled-off", Map.of());
        } else {
            chatMode.add(player.getUniqueId());
            plugin.command().send(player, "team-chat-toggled-on", Map.of());
        }
    }

    public boolean toggleSpy(UUID player) {
        return spyOptOut.remove(player);
    }

    public void remove(UUID player) {
        chatMode.remove(player);
    }

    public void removeAll(Collection<UUID> players) {
        chatMode.removeAll(players);
    }

    public void send(Player sender, Team team, String message) {
        Map<String, String> placeholders = Map.of(
                "team", team.name(),
                "player", sender.getName(),
                "message", message
        );
        Set<UUID> delivered = new HashSet<>();
        for (UUID memberId : team.members()) {
            Player member = Bukkit.getPlayer(memberId);
            if (member != null) {
                plugin.command().send(member, "team-chat", placeholders);
                delivered.add(memberId);
            }
        }

        String spyPermission = plugin.getConfig().getString("team-chat.spy-permission", "banditteams.spy");
        for (Player spy : Bukkit.getOnlinePlayers()) {
            if (spy.hasPermission(spyPermission) && !spyOptOut.contains(spy.getUniqueId()) && delivered.add(spy.getUniqueId())) {
                plugin.command().send(spy, "team-chat-spy", placeholders);
            }
        }

        String consoleFormat = plugin.messages().getString("team-chat-spy", "&8[SPY] [%team%] %player%: %message%");
        plugin.getServer().getConsoleSender().sendMessage(Text.component(replace(consoleFormat, placeholders)));
    }

    @EventHandler
    public void onAsyncChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (!chatMode.contains(player.getUniqueId())) return;

        Team team = plugin.teams().teamOf(player.getUniqueId());
        if (team == null || !team.teamChatEnabled()) {
            chatMode.remove(player.getUniqueId());
            return;
        }

        event.setCancelled(true);
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            Team currentTeam = plugin.teams().teamOf(player.getUniqueId());
            if (currentTeam != null && currentTeam.teamChatEnabled()) send(player, currentTeam, message);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        chatMode.remove(playerId);
        spyOptOut.remove(playerId);
    }

    private String replace(String input, Map<String, String> placeholders) {
        String result = input;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace("%" + entry.getKey() + "%", entry.getValue());
        }
        return result;
    }
}
