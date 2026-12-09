# BanditTeams

A Paper teams plugin with persistent crews, configurable team settings, private crew chat, invitations, join requests, team homes, PlaceholderAPI support and a fully configurable action-based GUI system.

## Requirements

- Paper 1.21.8+
- Java 21
- PlaceholderAPI (optional)

## Features

- Create crews with unique 2–10 character names (configurable).
- Invite players and accept or deny invitations.
- Request to join open crews; leaders can accept or deny requests.
- Member management and leader-only kicking.
- Crew chat mode, plus permission-based chat spy.
- Configurable join requests, crew chat and friendly fire.
- Set, remove and teleport to a crew home.
- Leader confirmation before disbanding a crew.
- Persistent data stored in plugins/BanditTeams/teams.yml.
- PlaceholderAPI placeholder: %banditteams_name%.
- Configurable commands, aliases, messages, menus, menu items and click actions.

## Commands

The main command and aliases are configured in config.yml. Defaults:

- /crew — open the main menu.
- /crew create <name>
- /crew invite <player>
- /crew accept <inviter> / /crew deny <inviter>
- /crew list / /crew members
- /crew kick <player>
- /crew joinrequest <crew>
- /crew acceptrequest <player> / /crew denyrequest <player>
- /crew settings
- /crew chat <message> / /crew togglechat
- /crew sethome / /crew removehome / /crew home
- /crew leave / /crew disband
- /crew spy — permission: banditteams.spy
- /banditteams reload
- /banditteams admin disband <crew>

The default aliases also include /team and /teams.

## Configuration files

| File | Purpose |
|---|---|
| config.yml | Gameplay limits, command name/aliases, expiry times and spy permission. |
| messages.yml | All player-facing messages and create-crew dialog text. |
| guis.yml | All inventory menus, item layouts, dynamic lists and click actions. |
| teams.yml | Persistent team data. Managed by the plugin; do not edit while the server is running. |

Older gui.yml and overig.yml files are no longer used.

## GUI Menu Builder

Menus are defined under menus: in guis.yml. Add as many menu IDs as you need and open them with [OPENMENU] <id>.

~~~yaml
menus:
  example:
    title: "&#d9a441&lEXAMPLE"
    size: 27
    items:
      close:
        slot: 22
        material: BARRIER
        display_name: "&cClose"
        lore:
          - "&7Close this inventory."
        actions:
          - "[MESSAGE] &7Closing menu..."
          - "[CLOSE]"
~~~

Items support:
- slot: 13 or slots: ["10-16", 20, 22]
- material, amount, display_name (or name), lore, glow, unbreakable, custom-model-data, enabled
- head: <player-or-placeholder> for player heads
- setting: <setting>, enabled-material, disabled-material
- Ordered actions: each action runs in the order listed.

### Dynamic menu contents

A menu can use populate and template to render data-backed entries:

- populate: teams
- populate: members
- populate: online-players

Set populate-slots to the slots used for entries. Slot ranges are supported. Add navigation.previous, navigation.page and navigation.next to enable pagination.

### Actions

| Action | Behavior |
|---|---|
| [OPENMENU] <id> | Open another menu. |
| [MESSAGE] <text> | Send a message. |
| [CLOSE] | Close the inventory. |
| [CREATETEAM] | Open the native Paper crew-creation dialog. |
| [INVITEPLAYER] | Open the invite-player menu (leader only). |
| [INVITEPLAYER] <player> | Invite an online player (leader only). |
| [TOGGLESETTING] <setting> | Toggle join-requests, team-chat or friendly-fire. |
| [REQUESTJOIN] <crew> | Request to join a crew. |
| [OPENMYTEAM] | Open the player's crew menu; opens creation if they have no crew. |
| [OPENALLTEAMS] | Open the all-teams menu. |
| [OPENMEMBERS] | Open the member menu. |
| [OPENSETTINGS] | Open crew settings. |
| [KICKPLAYER] <player> | Kick a member (leader only). |
| [LEAVE] | Leave the current crew. |
| [DISBAND] | Start/confirm crew disbanding. |
| [SETHOME] / [TEAMHOME] | Set or visit the crew home. |
| [PLAYER] <command> | Execute a command as the clicking player. |
| [CONSOLE] <command> | Execute a command as console. |
| [PAGE] next / [PAGE] previous | Change dynamic-content page. |

Item names, lore, menu titles and messages support legacy & colors, &#RRGGBB hex colors and Mars-style inline gradients such as <#d9a441:#f6d151>&lGradient text. Actions accept placeholders and run sequentially. For example:

~~~yaml
actions:
  - "[MESSAGE] &aHello %player%!"
  - "[OPENMENU] all-teams"
~~~

### Placeholders

Common placeholders: %player%, %uuid%, %team%, %leader%, %members%, %max_members%, %join_status%, %online%.

Dynamic member/player entries also provide %target%, %role% and %online%. Team setting placeholders include %setting_join-requests%, %setting_team-chat% and %setting_friendly-fire%. Setting items receive %status%.

## Permissions

- banditteams.use — use team commands (default: true).
- banditteams.admin — reload and administrative commands (default: op).
- banditteams.spy — see private crew chat spy messages (default: op).

## Upgrade notes

Existing teams.yml data is kept. Old root-level max-members and invite-duration-seconds values are migrated to the new nested config.yml settings. Player-facing text now lives in messages.yml; menu definitions live in guis.yml. On first upgrade, custom messages from the old config.yml and dialog/join-status text from overig.yml are copied into messages.yml.
