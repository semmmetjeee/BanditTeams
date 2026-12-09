package me.semmmetje.banditteams.listener;

import me.semmmetje.banditteams.BanditTeams;
import me.semmmetje.banditteams.storage.Team;
import me.semmmetje.banditteams.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.io.File;
import java.util.*;

public final class TeamGui implements Listener {
    private static final List<Integer> DEFAULT_SLOTS = List.of(10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34,37,38,39,40,41,42,43);
    private final BanditTeams plugin;
    private YamlConfiguration guis = new YamlConfiguration();

    public TeamGui(BanditTeams plugin) { this.plugin = plugin; reload(); }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "guis.yml");
        if (file.exists()) guis = YamlConfiguration.loadConfiguration(file);
        else guis = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "gui.yml"));
    }

    // Compatibility entry points used by commands. Layout and click behavior are config-driven.
    public void main(Player player) { open(player, guis.getString("main-menu", "main")); }
    public void teams(Player player) { open(player, guis.getString("all-teams-menu", "all-teams")); }
    public void members(Player player, Team team) { open(player, guis.getString("my-team-menu", "my-team"), Map.of("team", team.name())); }
    public void settings(Player player, Team team) { open(player, guis.getString("settings-menu", "team-settings"), Map.of("team", team.name())); }

    public void open(Player player, String id) { open(player, id, Map.of()); }

    public void open(Player player, String id, Map<String, String> context) {
        ConfigurationSection menu = guis.getConfigurationSection("menus." + id);
        if (menu == null) {
            player.sendMessage(Text.component(plugin.messages().getString("unknown-menu", "&cMenu not found: %menu%").replace("%menu%", id)));
            return;
        }
        int size = normalizeSize(menu.getInt("size", menu.getInt("rows", 3) * 9));
        Map<String, String> vars = variables(player, context);
        String title = apply(menu.getString("title", id), vars);
        MenuHolder holder = new MenuHolder(id, context, menu.getString("populate", ""), 0);
        Inventory inventory = Bukkit.createInventory(holder, size, Text.component(title));
        holder.inventory = inventory;

        ConfigurationSection border = menu.getConfigurationSection("border");
        if (border != null && border.getBoolean("enabled", true)) {
            ItemStack borderItem = build(player, border, vars);
            List<Integer> slots = slots(border, size, true);
            for (int slot : slots) inventory.setItem(slot, borderItem);
        }

        ConfigurationSection items = menu.getConfigurationSection("items");
        if (items != null) for (String key : items.getKeys(false)) {
            ConfigurationSection item = items.getConfigurationSection(key);
            if (item == null || !item.getBoolean("enabled", true)) continue;
            ItemStack stack = build(player, item, vars);
            for (int slot : slots(item, size, false)) {
                inventory.setItem(slot, stack);
                holder.actions.put(slot, item.getStringList("actions"));
            }
        }

        populate(player, menu, holder, vars);
        player.openInventory(inventory);
    }

    private void populate(Player viewer, ConfigurationSection menu, MenuHolder holder, Map<String, String> baseVars) {
        String type = holder.populate.toLowerCase(Locale.ROOT);
        if (type.isBlank()) return;
        ConfigurationSection template = menu.getConfigurationSection("template");
        if (template == null) return;
        List<Integer> slots = parseSlots(menu.getList("populate-slots"));
        if (slots.isEmpty()) slots = DEFAULT_SLOTS;
        List<Map<String, String>> entries = new ArrayList<>();
        if (type.equals("teams")) {
            for (Team team : sortedTeams()) entries.add(teamVariables(team));
        } else if (type.equals("members")) {
            Team team = findTeam(holder.context.get("team"));
            if (team != null) for (UUID uuid : team.members()) entries.add(memberVariables(uuid, team));
        } else if (type.equals("online-players") || type.equals("players")) {
            for (Player player : Bukkit.getOnlinePlayers()) if (!player.getUniqueId().equals(viewer.getUniqueId())) {
                Map<String, String> values = new HashMap<>();
                values.put("target", player.getName());
                values.put("player", player.getName());
                values.put("uuid", player.getUniqueId().toString());
                values.put("online", "&aOnline");
                entries.add(values);
            }
        }
        int pageSize = slots.size();
        int pages = Math.max(1, (int) Math.ceil(entries.size() / (double) pageSize));
        int page = Math.max(0, Math.min(holder.page, pages - 1));
        holder.page = page;
        for (int i = 0; i < pageSize && page * pageSize + i < entries.size(); i++) {
            Map<String, String> vars = new HashMap<>(baseVars);
            vars.putAll(entries.get(page * pageSize + i));
            int slot = slots.get(i);
            ItemStack stack = build(viewer, template, vars);
            inventorySet(holder, slot, stack);
            holder.actions.put(slot, template.getStringList("actions").stream().map(action -> apply(action, vars)).toList());
        }
        ConfigurationSection navigation = menu.getConfigurationSection("navigation");
        if (navigation != null) {
            setNavigation(viewer, holder, navigation.getConfigurationSection("previous"), page > 0, page, pages, "previous");
            setNavigation(viewer, holder, navigation.getConfigurationSection("next"), page < pages - 1, page, pages, "next");
            setNavigation(viewer, holder, navigation.getConfigurationSection("page"), true, page, pages, "page");
        }
    }

    private void setNavigation(Player player, MenuHolder holder, ConfigurationSection section, boolean visible, int page, int pages, String type) {
        if (section == null || !visible) return;
        int slot = section.getInt("slot", -1);
        if (slot < 0 || slot >= holder.inventory.getSize()) return;
        Map<String, String> vars = new HashMap<>(variables(player, holder.context));
        vars.put("page", String.valueOf(page + 1));
        vars.put("pages", String.valueOf(pages));
        holder.inventory.setItem(slot, build(player, section, vars));
        holder.actions.put(slot, List.of(type.equals("previous") ? "[PAGE] previous" : type.equals("next") ? "[PAGE] next" : "[MESSAGE] " + apply(section.getString("message", "&7Page %page%/%pages%"), vars)));
    }

    private void inventorySet(MenuHolder holder, int slot, ItemStack item) {
        if (slot >= 0 && slot < holder.inventory.getSize()) holder.inventory.setItem(slot, item);
    }

    private ItemStack build(Player player, ConfigurationSection section, Map<String, String> vars) {
        String materialName = section.getString("material", "STONE");
        String setting = section.getString("setting", "");
        if (!setting.isBlank()) {
            Team team = findTeam(vars.get("team"));
            boolean enabled = team != null && settingEnabled(team, setting);
            materialName = section.getString(enabled ? "enabled-material" : "disabled-material", materialName);
            vars = new HashMap<>(vars);
            vars.put("status", enabled ? "&a&lON" : "&c&lOFF");
        }
        Material material = Material.matchMaterial(materialName);
        if (material == null) material = Material.STONE;
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        Map<String, String> renderedVars = new HashMap<>(vars);
        if (meta != null) {
            meta.setDisplayName(Text.color(apply(section.getString("display_name", section.getString("name", "")), renderedVars)));
            List<String> lore = section.getStringList("lore").stream().map(line -> Text.color(apply(line, renderedVars))).toList();
            if (!lore.isEmpty()) meta.setLore(lore);
            if (section.getBoolean("glow", false)) meta.addEnchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES, org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
            if (meta instanceof SkullMeta skull && !section.getString("head", "").isBlank()) {
                OfflinePlayer owner = Bukkit.getOfflinePlayer(apply(section.getString("head"), renderedVars));
                skull.setOwningPlayer(owner);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private List<Integer> slots(ConfigurationSection section, int size, boolean border) {
        List<Integer> parsed = parseSlots(section.getList("slots"));
        if (parsed.isEmpty() && section.contains("slot")) parsed = List.of(section.getInt("slot"));
        if (parsed.isEmpty() && border) {
            List<Integer> result = new ArrayList<>();
            for (int i = 0; i < size; i++) if (i < 9 || i >= size - 9 || i % 9 == 0 || i % 9 == 8) result.add(i);
            return result;
        }
        return parsed.stream().filter(slot -> slot >= 0 && slot < size).distinct().toList();
    }

    private List<Integer> parseSlots(List<?> values) {
        if (values == null) return List.of();
        List<Integer> result = new ArrayList<>();
        for (Object value : values) {
            String raw = String.valueOf(value).trim();
            try {
                if (raw.contains("-")) {
                    String[] range = raw.split("-", 2);
                    int start = Integer.parseInt(range[0].trim()), end = Integer.parseInt(range[1].trim());
                    for (int i = Math.min(start, end); i <= Math.max(start, end); i++) result.add(i);
                } else result.add(Integer.parseInt(raw));
            } catch (NumberFormatException ignored) { }
        }
        return result.stream().distinct().toList();
    }

    @EventHandler
    public void click(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize()) return;
        List<String> actions = holder.actions.get(slot);
        if (actions == null) return;
        execute(player, holder, actions);
    }

    @EventHandler
    public void drag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder)) return;
        int topSize = event.getView().getTopInventory().getSize();
        if (event.getRawSlots().stream().anyMatch(slot -> slot < topSize)) event.setCancelled(true);
    }

    private void execute(Player player, MenuHolder holder, List<String> actions) {
        for (String raw : actions) {
            String action = apply(raw == null ? "" : raw.trim(), variables(player, holder.context));
            if (!action.startsWith("[") || !action.contains("]")) continue;
            int end = action.indexOf(']');
            String type = action.substring(1, end).trim().toUpperCase(Locale.ROOT);
            String value = action.substring(end + 1).trim();
            switch (type) {
                case "OPENMENU", "OPEN" -> open(player, value, holder.context);
                case "CLOSE" -> player.closeInventory();
                case "MESSAGE", "MSG" -> player.sendMessage(Text.component(value));
                case "PLAYER", "COMMAND", "CMD" -> Bukkit.dispatchCommand(player, value);
                case "CONSOLE" -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), value);
                case "CREATETEAM", "CREATE" -> { player.closeInventory(); plugin.command().beginCreate(player); }
                case "INVITEPLAYER", "INVITE" -> {
                    if (value.isBlank()) {
                        String inviteMenu = guis.getString("invite-menu", "invite-player");
                        Bukkit.getScheduler().runTask(plugin, () -> open(player, inviteMenu, holder.context));
                    } else plugin.command().inviteFromMenu(player, value);
                }
                case "TOGGLESETTING", "TOGGLE" -> plugin.command().toggleSettingFromMenu(player, value);
                case "REQUESTJOIN", "JOINREQUEST" -> plugin.command().requestFromMenu(player, value.isBlank() ? holder.context.getOrDefault("team", "") : value);
                case "OPENMYTEAM" -> {
                    Team team = plugin.teams().teamOf(player.getUniqueId());
                    if (team == null) { player.closeInventory(); plugin.command().beginCreate(player); }
                    else open(player, guis.getString("my-team-menu", "my-team"), Map.of("team", team.name()));
                }
                case "OPENALLTEAMS" -> open(player, guis.getString("all-teams-menu", "all-teams"));
                case "OPENMEMBERS" -> {
                    Team team = plugin.teams().teamOf(player.getUniqueId());
                    if (team != null) open(player, guis.getString("my-team-menu", "my-team"), Map.of("team", team.name()));
                }
                case "OPENSETTINGS" -> {
                    Team team = plugin.teams().teamOf(player.getUniqueId());
                    if (team != null) open(player, guis.getString("settings-menu", "team-settings"), Map.of("team", team.name()));
                }
                case "KICKPLAYER", "KICK" -> plugin.command().kickFromMenu(player, value);
                case "LEAVE" -> plugin.command().leaveFromMenu(player);
                case "DISBAND" -> plugin.command().disbandFromMenu(player);
                case "SETHOME" -> plugin.command().setHomeFromMenu(player);
                case "TEAMHOME", "HOME" -> plugin.command().homeFromMenu(player);
                case "PAGE" -> {
                    int next = value.equalsIgnoreCase("previous") ? holder.page - 1 : holder.page + 1;
                    openPage(player, holder, next);
                }
                default -> plugin.getLogger().warning("Unknown GUI action: [" + type + "]");
            }
        }
    }

    private void openPage(Player player, MenuHolder holder, int page) {
        Map<String, String> context = new HashMap<>(holder.context);
        ConfigurationSection menu = guis.getConfigurationSection("menus." + holder.id);
        if (menu == null) return;
        // Page is retained as a transient context value and consumed by open().
        open(player, holder.id, context, page);
    }

    private void open(Player player, String id, Map<String, String> context, int page) {
        ConfigurationSection menu = guis.getConfigurationSection("menus." + id);
        if (menu == null) { open(player, id, context); return; }
        int size = normalizeSize(menu.getInt("size", menu.getInt("rows", 3) * 9));
        Map<String, String> vars = variables(player, context);
        MenuHolder holder = new MenuHolder(id, context, menu.getString("populate", ""), page);
        Inventory inventory = Bukkit.createInventory(holder, size, Text.component(apply(menu.getString("title", id), vars)));
        holder.inventory = inventory;
        ConfigurationSection border = menu.getConfigurationSection("border");
        if (border != null && border.getBoolean("enabled", true)) {
            ItemStack stack = build(player, border, vars);
            for (int slot : slots(border, size, true)) inventory.setItem(slot, stack);
        }
        ConfigurationSection items = menu.getConfigurationSection("items");
        if (items != null) for (String key : items.getKeys(false)) {
            ConfigurationSection item = items.getConfigurationSection(key);
            if (item == null || !item.getBoolean("enabled", true)) continue;
            ItemStack stack = build(player, item, vars);
            for (int slot : slots(item, size, false)) { inventory.setItem(slot, stack); holder.actions.put(slot, item.getStringList("actions")); }
        }
        populate(player, menu, holder, vars);
        player.openInventory(inventory);
    }

    private Map<String, String> variables(Player player, Map<String, String> context) {
        Map<String, String> vars = new HashMap<>(context);
        vars.put("player", player.getName());
        vars.put("uuid", player.getUniqueId().toString());
        Team team = plugin.teams().teamOf(player.getUniqueId());
        if (team != null) vars.putAll(teamVariables(team));
        else vars.putIfAbsent("team", "");
        vars.put("online", String.valueOf(Bukkit.getOnlinePlayers().size()));
        vars.put("max_members", String.valueOf(plugin.getConfig().getInt("max-members", 10)));
        for (String key : List.of("join-requests", "team-chat", "friendly-fire")) {
            if (team != null) vars.put("setting_" + key, settingEnabled(team, key) ? "&aON" : "&cOFF");
        }
        return vars;
    }

    private Map<String, String> teamVariables(Team team) {
        Map<String, String> values = new HashMap<>();
        values.put("team", team.name());
        values.put("leader", name(team.leader()));
        values.put("members", String.valueOf(team.members().size()));
        values.put("max_members", String.valueOf(plugin.getConfig().getInt("max-members", 10)));
        values.put("join_status", team.members().size() >= plugin.getConfig().getInt("max-members", 10) ? "&cFull" : team.joinRequestsEnabled() ? "&aOpen" : "&cClosed");
        values.put("setting_join-requests", team.joinRequestsEnabled() ? "&aON" : "&cOFF");
        values.put("setting_team-chat", team.teamChatEnabled() ? "&aON" : "&cOFF");
        values.put("setting_friendly-fire", team.friendlyFireEnabled() ? "&aON" : "&cOFF");
        return values;
    }

    private Map<String, String> memberVariables(UUID id, Team team) {
        OfflinePlayer offline = Bukkit.getOfflinePlayer(id);
        Map<String, String> values = new HashMap<>();
        values.put("target", name(id));
        values.put("player", name(id));
        values.put("uuid", id.toString());
        values.put("role", id.equals(team.leader()) ? "&6Leader" : "&7Member");
        values.put("online", offline.isOnline() ? "&aOnline" : "&cOffline");
        return values;
    }

    private List<Team> sortedTeams() { return plugin.teams().allTeams().stream().sorted(Comparator.comparing(Team::name, String.CASE_INSENSITIVE_ORDER)).toList(); }
    private Team findTeam(String name) { if (name == null) return null; return plugin.teams().allTeams().stream().filter(team -> team.name().equalsIgnoreCase(name)).findFirst().orElse(null); }
    private boolean settingEnabled(Team team, String setting) { return switch (setting.toLowerCase(Locale.ROOT).replace("_", "-")) { case "join-requests", "requests" -> team.joinRequestsEnabled(); case "team-chat", "chat" -> team.teamChatEnabled(); case "friendly-fire", "friendlyfire" -> team.friendlyFireEnabled(); default -> false; }; }
    private String name(UUID id) { String value = Bukkit.getOfflinePlayer(id).getName(); return value == null ? id.toString().substring(0, 8) : value; }
    private String apply(String text, Map<String, String> values) { String result = text == null ? "" : text; for (Map.Entry<String, String> entry : values.entrySet()) result = result.replace("%" + entry.getKey() + "%", entry.getValue()); return result; }
    private int normalizeSize(int size) { size = Math.max(9, Math.min(54, size)); return size % 9 == 0 ? size : Math.min(54, ((size / 9) + 1) * 9); }

    private static final class MenuHolder implements InventoryHolder {
        private final String id;
        private final Map<String, String> context;
        private final String populate;
        private int page;
        private Inventory inventory;
        private final Map<Integer, List<String>> actions = new HashMap<>();
        private MenuHolder(String id, Map<String, String> context, String populate, int page) { this.id = id; this.context = new HashMap<>(context); this.populate = populate; this.page = page; }
        @Override public Inventory getInventory() { return inventory; }
    }
}
