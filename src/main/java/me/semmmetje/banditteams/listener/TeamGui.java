package me.semmmetje.banditteams.listener;

import me.semmmetje.banditteams.BanditTeams;
import me.semmmetje.banditteams.storage.Team;
import me.semmmetje.banditteams.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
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
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class TeamGui implements Listener {
  private static final int[] CONTENT={10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34,37,38,39,40,41,42,43}; private static final DateTimeFormatter LAST_SEEN=DateTimeFormatter.ofPattern("dd MMM. uuuu",Locale.ENGLISH).withZone(ZoneId.systemDefault());
  private final BanditTeams plugin; private YamlConfiguration gui;
  public TeamGui(BanditTeams plugin){this.plugin=plugin;reload();}
  public void reload(){gui=YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(),"gui.yml"));}
  public void main(Player viewer){reload();Inventory inv=base("main",Map.of(),new Holder(View.MAIN,"",0));for(String key:List.of("all-teams","my-team","create")){String path="main."+key;setIfValid(inv,gui.getInt(path+".slot",-1),item(material(path+".material",Material.PAPER),gui.getString(path+".name",key),gui.getStringList(path+".lore")));}viewer.openInventory(inv);}
  public void members(Player viewer,Team team){openMembers(viewer,team,0);}
  public void teams(Player viewer){openTeams(viewer,0);}
  public void settings(Player viewer,Team team){reload();Inventory inv=base("settings",Map.of("team",team.name()),new Holder(View.SETTINGS,team.name(),0));setIfValid(inv,gui.getInt("settings.requests.slot",21),settingItem("settings.requests",team.joinRequestsEnabled()));setIfValid(inv,gui.getInt("settings.team-chat.slot",23),settingItem("settings.team-chat",team.teamChatEnabled()));setIfValid(inv,gui.getInt("settings.friendly-fire.slot",25),settingItem("settings.friendly-fire",team.friendlyFireEnabled()));setBack(inv,"settings");viewer.openInventory(inv);}
  private void openMembers(Player viewer,Team team,int page){reload();List<UUID> members=team.members().stream().sorted(Comparator.comparing(this::name,String.CASE_INSENSITIVE_ORDER)).toList();int pages=pages(members.size());page=Math.max(0,Math.min(page,pages-1));Inventory inv=base("members",Map.of("team",team.name()),new Holder(View.MEMBERS,team.name(),page));for(int i=0,start=page*CONTENT.length;i<CONTENT.length&&start+i<members.size();i++)setIfValid(inv,CONTENT[i],memberItem(members.get(start+i),team));navigation(inv,View.MEMBERS,team.name(),page,pages);setBack(inv,"members");viewer.openInventory(inv);}
  private void openTeams(Player viewer,int page){reload();List<Team> teams=plugin.teams().allTeams().stream().sorted(Comparator.comparing(Team::name,String.CASE_INSENSITIVE_ORDER)).toList();int pages=pages(teams.size());page=Math.max(0,Math.min(page,pages-1));Inventory inv=base("teams",Map.of(),new Holder(View.TEAMS,"",page));for(int i=0,start=page*CONTENT.length;i<CONTENT.length&&start+i<teams.size();i++)setIfValid(inv,CONTENT[i],teamItem(teams.get(start+i)));String create="teams.create";setIfValid(inv,gui.getInt(create+".slot"),item(material(create+".material",Material.EMERALD),gui.getString(create+".name","Create Team"),gui.getStringList(create+".lore")));navigation(inv,View.TEAMS,"",page,pages);setBack(inv,"teams");viewer.openInventory(inv);}
  private Inventory base(String section,Map<String,String> vars,Holder holder){int defaultRows=section.equals("settings")?5:6;int rows=Math.max(1,Math.min(6,gui.getInt(section+".rows",defaultRows)));int size=rows*9;Inventory inv=Bukkit.createInventory(holder,size,Text.component(replace(gui.getString(section+".title","Teams"),vars)));Material material=material("shared.border.material",Material.BLACK_STAINED_GLASS_PANE);for(int i=0;i<size;i++){int row=i/9,column=i%9;if(row==0||row==rows-1||column==0||column==8)inv.setItem(i,item(material,gui.getString("shared.border.name"," "),List.of()));}return inv;}
  private void setIfValid(Inventory inventory,int slot,ItemStack stack){if(slot>=0&&slot<inventory.getSize())inventory.setItem(slot,stack);}
  private void setBack(Inventory inv,String section){String path=section+".back";setIfValid(inv,gui.getInt(path+".slot",-1),item(material(path+".material",Material.BARRIER),gui.getString(path+".name","&cGo Back"),gui.getStringList(path+".lore")));}
  private void navigation(Inventory inv,View view,String team,int page,int pages){if(page>0)setNav(inv,"previous",view,team,page);setNav(inv,"page",view,team,page,Map.of("page",String.valueOf(page+1),"pages",String.valueOf(pages)));if(page<pages-1)setNav(inv,"next",view,team,page);}
  private void setNav(Inventory inv,String type,View view,String team,int page){setNav(inv,type,view,team,page,Map.of());}
  private void setNav(Inventory inv,String type,View view,String team,int page,Map<String,String> vars){String base="shared.navigation."+type;inv.setItem(gui.getInt(base+".slot"),item(material(base+".material",Material.PAPER),replace(gui.getString(base+".name"," "),vars),gui.getStringList(base+".lore").stream().map(line->replace(line,vars)).toList()));}
  private ItemStack settingItem(String key,boolean enabled){Map<String,String> vars=Map.of("status",enabled?"&aEnabled":"&cDisabled");return item(material(key+(enabled?".enabled-material":".disabled-material"),Material.LIME_DYE),replace(gui.getString(key+".name","Setting"),vars),gui.getStringList(key+".lore").stream().map(line->replace(line,vars)).toList());}
  private ItemStack memberItem(UUID id,Team team){OfflinePlayer player=Bukkit.getOfflinePlayer(id);String playerName=name(id);String role=id.equals(team.leader())?"&#d9a441Leader":"&7Member";String status=gui.getString(player.isOnline()?"status-output.online":"status-output.offline",player.isOnline()?"&a&lONLINE":"&c&lOFFLINE");return head(player,gui.getString("members.member.name","%player%"),gui.getStringList("members.member.lore"),Map.of("player",playerName,"role",role,"online",status,"last_seen",lastSeen(player)));}
  private ItemStack teamItem(Team team){OfflinePlayer leader=Bukkit.getOfflinePlayer(team.leader());return head(leader,gui.getString("teams.team.name","%team%"),gui.getStringList("teams.team.lore"),Map.of("team",team.name(),"leader",name(team.leader()),"members",String.valueOf(team.members().size()),"max_members",String.valueOf(plugin.getConfig().getInt("max-members",10)),"join_status",joinStatus(team)));}
  private String lastSeen(OfflinePlayer player){if(player.isOnline())return gui.getString("last-seen-output.online","Now");long value=player.getLastSeen();return value<=0?gui.getString("last-seen-output.never","Never"):LAST_SEEN.format(Instant.ofEpochMilli(value));}
  private String joinStatus(Team team){if(team.members().size()>=plugin.getConfig().getInt("max-members",10))return plugin.overig().getString("teams.join-status.full","&#f6d151→ Dit team zit nu vol");if(!team.joinRequestsEnabled())return plugin.overig().getString("teams.join-status.disabled","&#f6d151→ Join verzoeken staan uit");return plugin.overig().getString("teams.join-status.available","&#f6d151→ Stuur een join verzoek");}
  private ItemStack head(OfflinePlayer owner,String title,List<String> lore,Map<String,String> values){ItemStack stack=new ItemStack(Material.PLAYER_HEAD);SkullMeta meta=(SkullMeta)stack.getItemMeta();meta.setOwningPlayer(owner);meta.setDisplayName(Text.color(replace(title,values)));meta.setLore(lore.stream().map(line->Text.color(replace(line,values))).toList());stack.setItemMeta(meta);return stack;}
  private ItemStack item(Material material,String title,List<String> lore){ItemStack stack=new ItemStack(material);ItemMeta meta=stack.getItemMeta();meta.setDisplayName(Text.color(title));meta.setLore(lore.stream().map(Text::color).toList());stack.setItemMeta(meta);return stack;}
  private Material material(String path,Material fallback){Material result=Material.matchMaterial(gui.getString(path,fallback.name()));return result==null?fallback:result;}
  private int pages(int count){return Math.max(1,(int)Math.ceil(count/(double)CONTENT.length));}
  private String name(UUID id){OfflinePlayer p=Bukkit.getOfflinePlayer(id);return p.getName()==null?id.toString().substring(0,8):p.getName();}
  private String replace(String text,Map<String,String> vars){for(var entry:vars.entrySet())text=text.replace("%"+entry.getKey()+"%",entry.getValue());return text;}
  @EventHandler public void click(InventoryClickEvent event){if(!(event.getInventory().getHolder() instanceof Holder holder))return;event.setCancelled(true);if(!(event.getWhoClicked() instanceof Player player))return;int slot=event.getRawSlot();if(slot<0||slot>=event.getInventory().getSize())return;if(holder.view==View.TEAMS&&slot==gui.getInt("teams.create.slot")){player.closeInventory();plugin.command().beginCreate(player);return;}if(holder.view==View.MAIN){if(slot==gui.getInt("main.all-teams.slot",-1)){teams(player);return;}if(slot==gui.getInt("main.my-team.slot",-1)){Team own=plugin.teams().teamOf(player.getUniqueId());if(own==null){player.closeInventory();plugin.command().beginCreate(player);}else members(player,own);return;}if(slot==gui.getInt("main.create.slot",-1)){player.closeInventory();plugin.command().beginCreate(player);return;}return;}if(holder.view==View.MEMBERS&&slot==gui.getInt("members.back.slot",-1)){main(player);return;}if(holder.view==View.SETTINGS&&slot==gui.getInt("settings.back.slot",-1)){main(player);return;}if(holder.view==View.TEAMS&&slot==gui.getInt("teams.back.slot",-1)){main(player);return;}if(holder.view==View.TEAMS){Team team=teamAt(holder.page,slot);if(team!=null){plugin.command().requestJoin(player,team);return;}}if(holder.view==View.SETTINGS){toggleSetting(player,holder,slot);return;}if(slot==gui.getInt("shared.navigation.previous.slot")&&holder.page>0)open(player,holder,holder.page-1);else if(slot==gui.getInt("shared.navigation.next.slot"))open(player,holder,holder.page+1);}
  private void toggleSetting(Player player,Holder holder,int slot){Team team=find(holder.team);if(team==null||!team.leader().equals(player.getUniqueId())){player.closeInventory();return;}if(slot==gui.getInt("settings.requests.slot"))plugin.teams().setJoinRequests(team,!team.joinRequestsEnabled());else if(slot==gui.getInt("settings.team-chat.slot"))plugin.teams().setTeamChat(team,!team.teamChatEnabled());else if(slot==gui.getInt("settings.friendly-fire.slot"))plugin.teams().setFriendlyFire(team,!team.friendlyFireEnabled());else return;Team updated=find(team.name());if(updated!=null){settings(player,updated);plugin.command().send(player,"settings-updated",Map.of());}}
  private Team teamAt(int page,int slot){for(int i=0;i<CONTENT.length;i++)if(CONTENT[i]==slot){List<Team> teams=plugin.teams().allTeams().stream().sorted(Comparator.comparing(Team::name,String.CASE_INSENSITIVE_ORDER)).toList();int index=page*CONTENT.length+i;return index<teams.size()?teams.get(index):null;}return null;}
  private Team find(String name){return plugin.teams().allTeams().stream().filter(team->team.name().equalsIgnoreCase(name)).findFirst().orElse(null);}
  private void open(Player player,Holder holder,int page){if(holder.view==View.TEAMS)openTeams(player,page);else{Team team=find(holder.team);if(team!=null)openMembers(player,team,page);}}
  private enum View{MAIN,MEMBERS,TEAMS,SETTINGS}
  private record Holder(View view,String team,int page) implements InventoryHolder{@Override public Inventory getInventory(){return null;}}
}
