# BanditTeams GUI Builder

All inventory menus are defined in `plugins/BanditTeams/guis.yml`. Add as many entries as you like under `menus:`; the menu ID is used by `[OPENMENU] <id>`. Reload with `/banditteams reload`.

## Menu structure

```yaml
menus:
  example:
    title: "&#d9a441&lMY MENU"
    size: 27
    border:
      material: BLACK_STAINED_GLASS_PANE
      display_name: " "
    items:
      close:
        slot: 22
        material: BARRIER
        display_name: "&cClose"
        lore:
          - "&7Close this menu."
        actions:
          - "[CLOSE]"
```

Items support `slot` or `slots` (including ranges such as `["10-16", "19-25"]`), `material`, `display_name` (or `name`), `lore`, `glow`, `enabled`, and an ordered `actions` list. A border can use explicit slots or defaults to the outer edge.

## Dynamic menus

A menu can populate item slots from live data:

- `populate: teams` — one template item per team.
- `populate: members` — one template item per member of the team in the menu context.
- `populate: online-players` — one template item per online player (excluding the viewer).

Use `template:` for the item definition and `populate-slots:` for the slots to fill. Add `navigation:` with `previous`, `page`, and `next` items for pagination.

Example:

```yaml
menus:
  all-teams:
    title: "&#d9a441&lALL TEAMS"
    size: 54
    populate: teams
    populate-slots: ["10-16", "19-25", "28-34", "37-43"]
    template:
      material: PLAYER_HEAD
      head: "%leader%"
      display_name: "&#d9a441%team%"
      lore:
        - "&7Leader: %leader%"
        - "&7Members: %members%/%max_members%"
      actions:
        - "[REQUESTJOIN] %team%"
```

## Actions

Actions run in the order listed. Parameters and placeholders are expanded before execution.

| Action | Description |
|---|---|
| `[OPENMENU] <id>` | Open another configured menu. |
| `[CLOSE]` | Close the inventory. |
| `[MESSAGE] <text>` | Send a message to the clicking player. |
| `[CREATETEAM]` | Open the native Paper team-creation dialog. |
| `[INVITEPLAYER]` | Open the configured invite menu. |
| `[INVITEPLAYER] <player>` | Invite a specific online player. |
| `[TOGGLESETTING] <setting>` | Toggle `join-requests`, `team-chat`, or `friendly-fire`. |
| `[REQUESTJOIN] [team]` | Send a join request for the named team (or the current menu team context). |
| `[OPENMYTEAM]` | Open the configured my-team menu; opens team creation if the player has no team. |
| `[OPENALLTEAMS]` | Open the configured all-teams menu. |
| `[OPENMEMBERS]` | Open the configured my-team menu. |
| `[OPENSETTINGS]` | Open the configured settings menu. |
| `[KICKPLAYER] <player>` | Kick a member (leader only). |
| `[LEAVE]` | Leave the current team. |
| `[DISBAND]` | Start/confirm team disbanding. |
| `[SETHOME]` | Set the team home (leader only). |
| `[TEAMHOME]` | Teleport to the team home. |
| `[PLAYER] <command>` | Execute a command as the clicking player. |
| `[CONSOLE] <command>` | Execute a command as console. |
| `[PAGE] next` / `[PAGE] previous` | Change the dynamic menu page. |

## Placeholders

Common placeholders: `%player%`, `%uuid%`, `%team%`, `%leader%`, `%members%`, `%max_members%`, `%join_status%`, and `%online%`.

Dynamic player entries also provide `%target%`, `%role%`, and `%online%`. Team settings provide `%setting_join-requests%`, `%setting_team-chat%`, and `%setting_friendly-fire%`. A setting item can use `setting: join-requests` with `enabled-material` and `disabled-material`; `%status%` is supplied automatically.
