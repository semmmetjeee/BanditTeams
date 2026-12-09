package me.semmmetje.banditteams.command;

import me.semmmetje.banditteams.BanditTeams;
import me.semmmetje.banditteams.storage.Team;
import me.semmmetje.banditteams.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.event.ClickCallback;
import java.util.*;

public final class TeamCommand implements CommandExecutor, TabCompleter {
  private final BanditTeams plugin; private final Map<UUID,Long> disbandConfirmations=new HashMap<>();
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
        .body(List.of(DialogBody.plainMessage(Text.component(plugin.messages().getString("dialogs.create.description","Choose a unique crew name.").replace("%min%",String.valueOf(plugin.getConfig().getInt("teams.name.min-length",2))).replace("%max%",String.valueOf(plugin.getConfig().getInt("teams.name.max-length",10)))))))
        .inputs(List.of(input))
        .build())
      .type(DialogType.confirmation(submit,cancel)));
    player.showDialog(dialog);
  }
  private void reopenCreateDialog(Player player,String value){
    player.closeDialog();
    Bukkit.getScheduler().runTask(plugin,()->{if(player.isOnline()&&plugin.teams().teamOf(player.getUniqueId())==null)openCreateDialog(player,value);});
  }

  @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){if(!(sender instanceof Player player)){msg(sender,"player-only",Map.of());return true;}if(args.length>0&&args[0].equalsIgnoreCase("spy")){if(!player.hasPermission(plugin.getConfig().getString("team-chat.spy-permission","banditteams.spy"))){msg(player,"no-permission",Map.of());return true;}if(plugin.chat().toggleSpy(player.getUniqueId()))msg(player,"team-chat-spy-enabled",Map.of());else msg(player,"team-chat-spy-disabled",Map.of());return true;}if(!player.hasPermission("banditteams.use")){msg(player,"no-permission",Map.of());return true;}if(args.length==0){plugin.gui().main(player);return true;}return switch(args[0].toLowerCase(Locale.ROOT)){case "create"->{if(args.length!=2){msg(player,"usage",Map.of());yield true;}yield create(player,args[1]);}case "invite"->plugin.invites().invite(player,args.length==2?args[1]:null);case "accept"->plugin.invites().accept(player,args.length==2?args[1]:null);case "deny"->plugin.invites().deny(player,args.length==2?args[1]:null);case "list"->{plugin.gui().teams(player);yield true;}case "members"->members(player);case "kick"->kick(player,args);case "joinrequest","request"->plugin.invites().request(player,args.length==2?args[1]:null);case "acceptrequest"->plugin.invites().acceptRequest(player,args.length==2?args[1]:null);case "denyrequest"->plugin.invites().denyRequest(player,args.length==2?args[1]:null);case "settings"->settings(player);case "chat","tc"->chat(player,args);case "togglechat"->toggleChat(player);case "sethome"->setHome(player);case "removehome","delhome"->removeHome(player);case "home"->home(player);case "leave"->leave(player);case "disband"->disband(player);default->{msg(player,"usage",Map.of());yield true;}};}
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
  private boolean members(Player player){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return true;}plugin.gui().members(player,team);return true;}
  private boolean settings(Player player){Team team=leaderTeam(player);if(team==null)return true;plugin.gui().settings(player,team);return true;}
  private boolean chat(Player player,String[] args){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return true;}if(!team.teamChatEnabled()){msg(player,"team-chat-disabled",Map.of());return true;}if(args.length<2){msg(player,"usage",Map.of());return true;}plugin.chat().send(player,team,String.join(" ",Arrays.copyOfRange(args,1,args.length)));return true;}
  private boolean toggleChat(Player player){
    plugin.chat().toggleChat(player,plugin.teams().teamOf(player.getUniqueId()));
    return true;
  }
  private boolean setHome(Player player){Team team=leaderTeam(player);if(team==null)return true;plugin.teams().setHome(team,player.getLocation());msg(player,"home-set",Map.of());return true;}
  private boolean removeHome(Player player){Team team=leaderTeam(player);if(team==null)return true;if(team.home()==null){msg(player,"home-not-set",Map.of());return true;}plugin.teams().setHome(team,null);msg(player,"home-removed",Map.of());return true;}
  private boolean home(Player player){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return true;}if(team.home()==null){msg(player,"home-not-set",Map.of());return true;}player.teleport(team.home());msg(player,"home-teleported",Map.of());return true;}
  private boolean leave(Player player){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return true;}if(team.leader().equals(player.getUniqueId())){msg(player,"leader-cannot-leave",Map.of());return true;}plugin.teams().removeMember(team,player.getUniqueId());plugin.chat().remove(player.getUniqueId());msg(player,"left-crew",Map.of("team",team.name()));for(UUID id:team.members()){Player member=Bukkit.getPlayer(id);if(member!=null)msg(member,"member-left",Map.of("player",player.getName()));}return true;}
  private boolean disband(Player player){Team team=leaderTeam(player);if(team==null)return true;long now=System.currentTimeMillis();Long expires=disbandConfirmations.get(player.getUniqueId());if(expires==null||expires<now){disbandConfirmations.put(player.getUniqueId(),now+15_000);msg(player,"disband-confirmation",Map.of());return true;}disbandConfirmations.remove(player.getUniqueId());if(plugin.teams().disband(team)){plugin.chat().removeAll(team.members());for(UUID id:team.members()){Player member=Bukkit.getPlayer(id);if(member!=null&&member!=player)msg(member,"disbanded-member",Map.of("team",team.name()));}msg(player,"disbanded",Map.of("team",team.name()));}return true;}
  public boolean admin(CommandSender sender,String[] args){if(args.length!=2||!args[0].equalsIgnoreCase("disband")){msg(sender,"admin-usage",Map.of());return true;}Team team=plugin.teams().allTeams().stream().filter(value->value.name().equalsIgnoreCase(args[1])).findFirst().orElse(null);if(team==null){msg(sender,"crew-not-found",Map.of());return true;}if(plugin.teams().disband(team)){plugin.chat().removeAll(team.members());for(UUID id:team.members()){Player member=Bukkit.getPlayer(id);if(member!=null)msg(member,"disbanded-member",Map.of("team",team.name()));}msg(sender,"admin-disbanded",Map.of("team",team.name()));}return true;}
  // Public action bridge used by the configurable GUI action engine.
  public void inviteFromMenu(Player player,String target){plugin.invites().invite(player,target);}
  public void acceptInviteFromMenu(Player player,String inviter){plugin.invites().accept(player,inviter);}
  public void denyInviteFromMenu(Player player,String inviter){plugin.invites().deny(player,inviter);}
  public void acceptRequestFromMenu(Player player,String target){plugin.invites().acceptRequest(player,target);}
  public void denyRequestFromMenu(Player player,String target){plugin.invites().denyRequest(player,target);}
  public void openInviteMenu(Player player){Team team=leaderTeam(player);if(team==null)return;plugin.gui().openInvite(player,team);}
  public void kickFromMenu(Player player,String target){kick(player,new String[]{"kick",target});}
  public void requestFromMenu(Player player,String team){plugin.invites().request(player,team);}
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
  public void leaveFromMenu(Player player){leave(player);if(plugin.teams().teamOf(player.getUniqueId())==null){player.closeInventory();plugin.gui().main(player);}}
  public void disbandFromMenu(Player player){disband(player);if(plugin.teams().teamOf(player.getUniqueId())==null){player.closeInventory();plugin.gui().main(player);}}
  public void setHomeFromMenu(Player player){setHome(player);}
  public void removeHomeFromMenu(Player player){removeHome(player);}
  public void toggleChatFromMenu(Player player){toggleChat(player);}
  public void homeFromMenu(Player player){home(player);}
  private boolean kick(Player player,String[] args){Team team=leaderTeam(player);if(team==null)return true;if(args.length!=2){msg(player,"usage",Map.of());return true;}OfflinePlayer target=Bukkit.getOfflinePlayer(args[1]);if(target.getName()==null||!team.members().contains(target.getUniqueId())){msg(player,"player-not-found",Map.of());return true;}if(target.getUniqueId().equals(team.leader())){msg(player,"cannot-kick-leader",Map.of());return true;}plugin.teams().removeMember(team,target.getUniqueId());plugin.chat().remove(target.getUniqueId());msg(player,"kicked",Map.of("player",target.getName()));if(target.isOnline()&&target.getPlayer()!=null)msg(target.getPlayer(),"kicked-target",Map.of("team",team.name()));return true;}
  private Team leaderTeam(Player player){Team team=plugin.teams().teamOf(player.getUniqueId());if(team==null){msg(player,"not-in-team",Map.of());return null;}if(!team.leader().equals(player.getUniqueId())){msg(player,"leader-only",Map.of());return null;}return team;}
  public void send(CommandSender target,String key,Map<String,String> vars){msg(target,key,vars);}
  private void msg(CommandSender target,String key,Map<String,String> vars){
    String value=plugin.messages().getString(key,"");
    Map<String,String> all=new HashMap<>(vars);
    all.put("prefix",plugin.messages().getString("prefix",""));
    all.put("duration",String.valueOf(plugin.getConfig().getLong("invites.duration-seconds",60)));
    all.put("min",String.valueOf(plugin.getConfig().getInt("teams.name.min-length",2)));
    all.put("max",String.valueOf(plugin.getConfig().getInt("teams.name.max-length",10)));
    for(var entry:all.entrySet()) value=value.replace("%"+entry.getKey()+"%",entry.getValue());
    target.sendMessage(Text.component(value));
  }
  @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){if(args.length==1){List<String> values=new ArrayList<>(List.of("create","invite","accept","deny","list","members","kick","joinrequest","acceptrequest","denyrequest","settings","chat","tc","togglechat","sethome","removehome","delhome","home","leave","disband"));if(sender.hasPermission(plugin.getConfig().getString("team-chat.spy-permission","banditteams.spy")))values.add("spy");return values.stream().filter(s->s.startsWith(args[0].toLowerCase())).toList();}if(args.length==2&&List.of("joinrequest","request").contains(args[0].toLowerCase()))return plugin.invites().completeTeams(args[1]);if(args.length==2&&List.of("invite","kick","accept","deny","acceptrequest","denyrequest").contains(args[0].toLowerCase()))return plugin.invites().completePlayers(args[1]);return List.of();}
}
