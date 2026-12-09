package me.semmmetje.banditteams.command;

import me.semmmetje.banditteams.BanditTeams;
import me.semmmetje.banditteams.storage.Team;
import me.semmmetje.banditteams.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.event.ClickCallback;
import java.util.*;

public final class TeamCommand implements CommandExecutor, TabCompleter, Listener {
  private record Invite(UUID inviter,String team,long expiresAt){} private record Request(UUID player,long expiresAt){}
  private final BanditTeams plugin; private final Map<UUID,Invite> invites=new HashMap<>(); private final Map<String,Map<UUID,Request>> requests=new HashMap<>(); private final Set<UUID> teamChatUsers=Collections.synchronizedSet(new HashSet<>()); private final Set<UUID> spyDisabled=Collections.synchronizedSet(new HashSet<>()); private final Map<UUID,Long> disbandConfirmations=new HashMap<>();
  public TeamCommand(BanditTeams plugin){this.plugin=plugin;}
  public void beginCreate(Player player){if(plugin.teams().teamOf(player.getUniqueId())!=null){msg(player,"already-in-team",Map.of());return;}openCreateDialog(player,"");}
  private void openCreateDialog(Player player,String initial){
    DialogInput input=DialogInput.text("team_name",Text.component(plugin.messages().getString("dialogs.create.input-label","Crew name")))
      .width(300).labelVisible(true).initial(initial).maxLength(Math.max(1, Math.min(64, plugin.getConfig().getInt("teams.name.max-length",10)))).build();
    DialogAction confirm=DialogAction.customClick((response,audience)->{
      if(!(audience instanceof Player callbackPlayer))return;
      String submitted=response.getText("team_name");
      String name=submitted==null?"":submitted.trim();
      if(!validTeamName(name)){
        msg(callbackPlayer,"invalid-name",Map.of());
        reopenCreateDialog(callbackPlayer,name);
        return;
      }
      if(plugin.teams().teamOf(callbackPlayer.getUniqueId())!=null){msg(callbackPlayer,"already-in-team",Map.of());return;}
      if(plugin.teams().nameTaken(name)){
        msg(callbackPlayer,"name-taken",Map.of());
        reopenCreateDialog(callbackPlayer,name);
        return;
      }
      create(callbackPlayer,name);
    },ClickCallback.Options.builder().uses(1).build());
    ActionButton submit=ActionButton.create(Text.component(plugin.messages().getString("dialogs.create.create-button","Create crew")),Text.component(plugin.messages().getString("dialogs.create.create-tooltip","Create your crew")),150,confirm);
    ActionButton cancel=ActionButton.create(Text.component(plugin.messages().getString("dialogs.create.cancel-button","Cancel")),Text.component(plugin.messages().getString("dialogs.create.cancel-tooltip","Cancel crew creation")),150,null);
    Dialog dialog=Dialog.create(builder->builder.empty()
      .base(DialogBase.builder(Text.component(plugin.messages().getString("dialogs.create.title","Create a crew")))
        .canCloseWithEscape(true)
        .body(List.of(DialogBody.plainMessage(Text.component(plugin.messages().getString("dialogs.create.description","Choose a unique crew name.")))))
        .inputs(List.of(input))
        .build())
      .type(DialogType.confirmation(submit,cancel)));
    player.showDialog(dialog);
  }
  private void reopenCreateDialog(Player player,String value){
    player.closeDialog();
    Bukkit.getScheduler().runTask(plugin,()->{if(player.isOnline()&&plugin.teams().teamOf(player.getUniqueId())==null)openCreateDialog(player,value);});
  }
  @EventHandler
  public void chat(AsyncChatEvent event) {
    Player player = event.getPlayer();
    if (!teamChatUsers.contains(player.getUniqueId())) return;
    Team team = plugin.teams().teamOf(player.getUniqueId());
    if (team == null || !team.teamChatEnabled()) {
      teamChatUsers.remove(player.getUniqueId());
      return;
    }
    event.setCancelled(true);
    String message = PlainTextComponentSerializer.plainText().serialize(event.message());
    Bukkit.getScheduler().runTask(plugin, () -> {
      if (player.isOnline()) {
        Team current = plugin.teams().teamOf(player.getUniqueId());
        if (current != null && current.teamChatEnabled()) sendTeamChat(player, current, message);
      }
    });
  }
  @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){if(!(sender instanceof Player player)){msg(sender,"player-only",Map.of());return true;}if(args.length>0&&args[0].equalsIgnoreCase("spy")){if(!player.hasPermission(plugin.getConfig().getString("team-chat.spy-permission","banditteams.spy"))){msg(player,"no-permission",Map.of());return true;}if(spyDisabled.remove(player.getUniqueId()))msg(player,"team-chat-spy-enabled",Map.of());else{spyDisabled.add(player.getUniqueId());msg(player,"team-chat-spy-disabled",Map.of());}return true;}if(!player.hasPermission("banditteams.use")){msg(player,"no-permission",Map.of());return true;}if(args.length==0){plugin.gui().main(player);return true;}return switch(args[0].toLowerCase(Locale.ROOT)){case "create"->{if(args.length!=2){msg(player,"usage",Map.of());yield true;}yield create(player,args[1]);}case "invite"->invite(player,args);case "accept"->accept(player,args);case "deny"->deny(player,args);case "list"->{plugin.gui().teams(player);yield true;}case "members"->members(player);case "kick"->kick(player,args);case "joinrequest","request"->request(player,args);case "acceptrequest"->acceptRequest(player,args);case "denyrequest"->denyRequest(player,args);case "settings"->settings(player);case "chat","tc"->chat(player,args);case "togglechat"->toggleChat(player);case "sethome"->setHome(player);case "removehome","delhome"->removeHome(player);case "home"->home(player);case "leave"->leave(player);case "disband"->disband(player);default->{msg(player,"usage",Map.of());yield true;}};}
  private boolean validTeamName(String name){
    int min=plugin.getConfig().getInt("teams.name.min-length",2);
    int max=plugin.getConfig().getInt("teams.name.max-length",10);
    String pattern=plugin.getConfig().getString("teams.name.pattern","^[A-Za-z0-9]+$");
    if (name == null || name.length() < min || name.length() > max) return false;
    try { return name.matches(pattern); }
    catch (java.util.regex.PatternSyntaxException exception) {
      plugin.getLogger().warning("Invalid teams.name.pattern in config.yml; falling back to alphanumeric names.");
      return name.matches("[A-Za-z0-9]+");
    }
  }
  private boolean create(Player player,String name){if(!validTeamName(name)){msg(player,"invalid-name",Map.of());return true;}if(plugin.teams().teamOf(player.getUniqueId())!=null){msg(player,"already-in-team",Map.of());return true;}if(plugin.teams().nameTaken(name)){msg(player,"name-taken",Map.of());return true;}Team created=plugin.teams().create(name,player.getUniqueId());if(created==null){msg(player,"name-taken",Map.of());return true;}msg(player,"created",Map.of("team",name));return true;}
  private boolean invite(Player player,String[] args){Team team=leaderTeam(player);if(team==null)return true;if(team.members().size()>=plugin.getConfig().getInt("teams.max-members",10)){msg(player,"team-full",Map.of());return true;}if(args.length!=2){msg(player,"usage",Map.of());return true;}Player target=Bukkit.getPlayerExact(args[1]);if(target==null){msg(player,"player-not-found",Map.of());return true;}if(plugin.teams().teamOf(target.getUniqueId())!=null){msg(player,"target-in-team",Map.of());return true;}long expires=System.currentTimeMillis()+plugin.getConfig().getLong("invites.duration-seconds",60)*1000;invites.put(target.getUniqueId(),new Invite(player.getUniqueId(),team.name(),expires));msg(player,"invited",Map.of("player",target.getName(),"team",team.name()));msg(target,"invite-received",Map.of("player",player.getName(),"team",team.name()));return true;}
  private boolean accept(Player player,String[] args){Invite invite=validInvite(player,args);if(invite==null)return true;Team team=plugin.teams().teamOf(invite.inviter());if(team==null||!team.name().equalsIgnoreCase(invite.team())){msg(player,"invite-expired",Map.of());return true;}if(!plugin.teams().addMember(team,player.getUniqueId(),plugin.getConfig().getInt("teams.max-members",10))){msg(player,"team-full",Map.of());return true;}invites.remove(player.getUniqueId());joined(player,team);return true;}
  private boolean deny(Player player,String[] args){if(validInvite(player,args)==null)return true;invites.remove(player.getUniqueId());msg(player,"denied",Map.of());return true;}
  private Invite validInvite(Player player,String[] args){if(args.length!=2){msg(player,"usage",Map.of());return null;}Invite invite=invites.get(player.getUniqueId());if(invite==null||invite.expiresAt()<System.currentTimeMillis()){invites.remove(player.getUniqueId());msg(player,"invite-expired",Map.of());return null;}OfflinePlayer inviter=Bukkit.getOfflinePlayer(invite.inviter());if(inviter.getName()==null||!inviter.getName().equalsIgnoreCase(args[1])){msg(player,"invite-expired",Map.of());return null;}return invite;}
  private boolean request(Player player,String[] args){if(args.length!=2){msg(player,"usage",Map.of());return true;}Team team=plugin.teams().allTeams().stream().filter(t->t.name().equalsIgnoreCase(args[1])).findFirst().orElse(null);if(team==null){msg(player,"player-not-found",Map.of());return true;}return requestJoin(player,team);}
  public boolean requestJoin(Player player,Team team){if(plugin.teams().teamOf(player.getUniqueId())!=null){msg(player,"already-in-team",Map.of());return true;}if(team.members().size()>=plugin.getConfig().getInt("teams.max-members",10)){msg(player,"team-full",Map.of());return true;}if(!team.joinRequestsEnabled()){msg(player,"join-requests-disabled",Map.of());return true;}requests.computeIfAbsent(team.name().toLowerCase(Locale.ROOT),ignored->new HashMap<>()).put(player.getUniqueId(),new Request(player.getUniqueId(),System.currentTimeMillis()+plugin.getConfig().getLong("join-requests.duration-seconds",60)*1000));msg(player,"join-request-sent",Map.of("team",team.name()));Player leader=Bukkit.getPlayer(team.leader());if(leader!=null)msg(leader,"join-request-received",Map.of("player",player.getName()));return true;}
  private boolean acceptRequest(Player leader,String[] args){Team team=leaderTeam(leader);if(team==null)return true;Player target=requestPlayer(leader,team,args);if(target==null)return true;if(!plugin.teams().addMember(team,target.getUniqueId(),plugin.getConfig().getInt("teams.max-members",10))){msg(leader,"team-full",Map.of());return true;}removeRequest(team,target.getUniqueId());msg(leader,"request-accepted",Map.of("player",target.getName()));joined(target,team);return true;}
  private boolean denyRequest(Player leader,String[] args){Team team=leaderTeam(leader);if(team==null)return true;Player target=requestPlayer(leader,team,args);if(target==null)return true;removeRequest(team,target.getUniqueId());msg(leader,"request-denied",Map.of());return true;}
  private Player requestPlayer(Player leader,Team team,String[] args){if(args.length!=2){msg(leader,"usage",Map.of());return null;}Player target=Bukkit.getPlayerExact(args[1]);Map<UUID,Request> pending=requests.get(team.name().toLowerCase(Locale.ROOT));if(target==null||pending==null||!pending.containsKey(target.getUniqueId())||pending.get(target.getUniqueId()).expiresAt()<System.currentTimeMillis()){msg(leader,"no-join-request",Map.of());return null;}return target;}
  private void removeRequest(Team team,UUID id){Map<UUID,Request> pending=requests.get(team.name().toLowerCase(Locale.ROOT));if(pending!=null)pending.remove(id);}
  private boolean members(Player player){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return true;}plugin.gui().members(player,team);return true;}
  private boolean settings(Player player){Team team=leaderTeam(player);if(team==null)return true;plugin.gui().settings(player,team);return true;}
  private boolean chat(Player player,String[] args){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return true;}if(!team.teamChatEnabled()){msg(player,"team-chat-disabled",Map.of());return true;}if(args.length<2){msg(player,"usage",Map.of());return true;}sendTeamChat(player,team,String.join(" ",Arrays.copyOfRange(args,1,args.length)));return true;}
  private boolean toggleChat(Player player){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return true;}if(!team.teamChatEnabled()){msg(player,"team-chat-disabled",Map.of());return true;}if(teamChatUsers.remove(player.getUniqueId()))msg(player,"team-chat-toggled-off",Map.of());else{teamChatUsers.add(player.getUniqueId());msg(player,"team-chat-toggled-on",Map.of());}return true;}
  private boolean setHome(Player player){Team team=leaderTeam(player);if(team==null)return true;plugin.teams().setHome(team,player.getLocation());msg(player,"home-set",Map.of());return true;}
  private boolean removeHome(Player player){Team team=leaderTeam(player);if(team==null)return true;if(team.home()==null){msg(player,"home-not-set",Map.of());return true;}plugin.teams().setHome(team,null);msg(player,"home-removed",Map.of());return true;}
  private boolean home(Player player){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return true;}if(team.home()==null){msg(player,"home-not-set",Map.of());return true;}player.teleport(team.home());msg(player,"home-teleported",Map.of());return true;}
  private boolean leave(Player player){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return true;}if(team.leader().equals(player.getUniqueId())){msg(player,"leader-cannot-leave",Map.of());return true;}plugin.teams().removeMember(team,player.getUniqueId());teamChatUsers.remove(player.getUniqueId());msg(player,"left-crew",Map.of("team",team.name()));for(UUID id:team.members()){Player member=Bukkit.getPlayer(id);if(member!=null)msg(member,"member-left",Map.of("player",player.getName()));}return true;}
  private boolean disband(Player player){Team team=leaderTeam(player);if(team==null)return true;long now=System.currentTimeMillis();Long expires=disbandConfirmations.get(player.getUniqueId());if(expires==null||expires<now){disbandConfirmations.put(player.getUniqueId(),now+15_000);msg(player,"disband-confirmation",Map.of());return true;}disbandConfirmations.remove(player.getUniqueId());if(plugin.teams().disband(team)){teamChatUsers.removeAll(team.members());for(UUID id:team.members()){Player member=Bukkit.getPlayer(id);if(member!=null&&member!=player)msg(member,"disbanded-member",Map.of("team",team.name()));}msg(player,"disbanded",Map.of("team",team.name()));}return true;}
  public boolean admin(CommandSender sender,String[] args){if(args.length!=2||!args[0].equalsIgnoreCase("disband")){msg(sender,"admin-usage",Map.of());return true;}Team team=plugin.teams().allTeams().stream().filter(value->value.name().equalsIgnoreCase(args[1])).findFirst().orElse(null);if(team==null){msg(sender,"crew-not-found",Map.of());return true;}if(plugin.teams().disband(team)){teamChatUsers.removeAll(team.members());for(UUID id:team.members()){Player member=Bukkit.getPlayer(id);if(member!=null)msg(member,"disbanded-member",Map.of("team",team.name()));}msg(sender,"admin-disbanded",Map.of("team",team.name()));}return true;}
  private void sendTeamChat(Player player,Team team,String text){Map<String,String> values=Map.of("team",team.name(),"player",player.getName(),"message",text);Set<UUID> sent=new HashSet<>();for(UUID id:team.members()){Player member=Bukkit.getPlayer(id);if(member!=null){msg(member,"team-chat",values);sent.add(id);}}for(Player spy:Bukkit.getOnlinePlayers()){if(spy.hasPermission(plugin.getConfig().getString("team-chat.spy-permission","banditteams.spy"))&&!spyDisabled.contains(spy.getUniqueId())&&sent.add(spy.getUniqueId()))msg(spy,"team-chat-spy",values);}String consoleFormat=plugin.messages().getString("team-chat-spy","&8[SPY] [%team%] %player%: %message%");plugin.getServer().getConsoleSender().sendMessage(Text.component(replace(consoleFormat,values)));}
  private String replace(String text,Map<String,String> values){for(var entry:values.entrySet())text=text.replace("%"+entry.getKey()+"%",entry.getValue());return text;}
  // Public action bridge used by the configurable GUI action engine.
  public void inviteFromMenu(Player player,String target){invite(player,new String[]{"invite",target});}
  public void openInviteMenu(Player player){Team team=leaderTeam(player);if(team==null)return;plugin.gui().openInvite(player,team);}
  public void kickFromMenu(Player player,String target){kick(player,new String[]{"kick",target});}
  public void requestFromMenu(Player player,String team){request(player,new String[]{"request",team});}
  public void toggleSettingFromMenu(Player player,String setting){
    Team team=leaderTeam(player);if(team==null)return;
    switch(setting.toLowerCase(Locale.ROOT).replace("_","-")){
      case "join-requests","requests" -> plugin.teams().setJoinRequests(team,!team.joinRequestsEnabled());
      case "team-chat","chat" -> plugin.teams().setTeamChat(team,!team.teamChatEnabled());
      case "friendly-fire","friendlyfire" -> plugin.teams().setFriendlyFire(team,!team.friendlyFireEnabled());
      default -> {player.sendMessage(Text.component("&cUnknown team setting: "+setting));return;}
    }
    Team updated=plugin.teams().teamOf(player.getUniqueId());
    if(updated!=null)plugin.gui().settings(player,updated);
    msg(player,"settings-updated",Map.of());
  }
  public void leaveFromMenu(Player player){leave(player);}
  public void disbandFromMenu(Player player){disband(player);}
  public void setHomeFromMenu(Player player){setHome(player);}
  public void homeFromMenu(Player player){home(player);}
  private boolean kick(Player player,String[] args){Team team=leaderTeam(player);if(team==null)return true;if(args.length!=2){msg(player,"usage",Map.of());return true;}OfflinePlayer target=Bukkit.getOfflinePlayer(args[1]);if(target.getName()==null||!team.members().contains(target.getUniqueId())){msg(player,"player-not-found",Map.of());return true;}if(target.getUniqueId().equals(team.leader())){msg(player,"cannot-kick-leader",Map.of());return true;}plugin.teams().removeMember(team,target.getUniqueId());teamChatUsers.remove(target.getUniqueId());msg(player,"kicked",Map.of("player",target.getName()));if(target.isOnline()&&target.getPlayer()!=null)msg(target.getPlayer(),"kicked-target",Map.of("team",team.name()));return true;}
  private Team leaderTeam(Player player){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return null;}if(!team.leader().equals(player.getUniqueId())){msg(player,"leader-only",Map.of());return null;}return team;}
  private void joined(Player player,Team team){msg(player,"accepted",Map.of("team",team.name()));for(UUID id:team.members()){Player member=Bukkit.getPlayer(id);if(member!=null&&!member.equals(player))msg(member,"member-joined",Map.of("player",player.getName()));}}
  public void send(CommandSender target,String key,Map<String,String> vars){msg(target,key,vars);}
  private void msg(CommandSender target,String key,Map<String,String> vars){
    String value=plugin.messages().getString(key,"");
    Map<String,String> all=new HashMap<>(vars);
    all.put("prefix",plugin.messages().getString("prefix",""));
    all.put("duration",String.valueOf(plugin.getConfig().getLong("invites.duration-seconds",60)));
    for(var entry:all.entrySet()) value=value.replace("%"+entry.getKey()+"%",entry.getValue());
    target.sendMessage(Text.component(value));
  }
  @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){if(args.length==1){List<String> values=new ArrayList<>(List.of("create","invite","accept","deny","list","members","kick","joinrequest","acceptrequest","denyrequest","settings","chat","togglechat","sethome","removehome","home","leave","disband"));if(sender.hasPermission(plugin.getConfig().getString("team-chat.spy-permission","banditteams.spy")))values.add("spy");return values.stream().filter(s->s.startsWith(args[0].toLowerCase())).toList();}if(args.length==2&&args[0].equalsIgnoreCase("joinrequest"))return plugin.teams().allTeams().stream().map(Team::name).filter(s->s.toLowerCase().startsWith(args[1].toLowerCase())).toList();if(args.length==2&&List.of("invite","kick","accept","deny","acceptrequest","denyrequest").contains(args[0].toLowerCase()))return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(s->s.toLowerCase().startsWith(args[1].toLowerCase())).toList();return List.of();}
}
