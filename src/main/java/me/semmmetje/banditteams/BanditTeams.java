package me.semmmetje.banditteams;

import me.semmmetje.banditteams.command.TeamCommand;
import me.semmmetje.banditteams.listener.TeamPvpListener;
import me.semmmetje.banditteams.listener.TeamGui;
import me.semmmetje.banditteams.storage.TeamStore;
import me.semmmetje.banditteams.util.TeamExpansion;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.Arrays;
import java.util.List;

public final class BanditTeams extends JavaPlugin {
  private TeamStore teams; private YamlConfiguration overig; private TeamExpansion expansion; private TeamCommand command; private TeamGui gui; private Command crewCommand;

  @Override public void onEnable(){
    saveDefaultConfig();saveResource("guis.yml",false);saveResource("gui.yml",false);saveResource("overig.yml",false);reloadOverig();teams=new TeamStore(this);gui=new TeamGui(this);command=new TeamCommand(this);
    registerCrewCommand();
    PluginCommand reload=getCommand("banditteams");
    if(reload==null){getLogger().severe("Missing /banditteams command.");getServer().getPluginManager().disablePlugin(this);return;}
    reload.setExecutor((sender,unused,label,args)->{
      if(!sender.hasPermission("banditteams.admin")){command.send(sender,"no-permission",java.util.Map.of());return true;}
      if(args.length==1&&args[0].equalsIgnoreCase("reload")){reloadConfig();reloadOverig();gui.reload();registerCrewCommand();command.send(sender,"reloaded",java.util.Map.of());return true;}
      if(args.length>=1&&args[0].equalsIgnoreCase("admin")){return command.admin(sender,java.util.Arrays.copyOfRange(args,1,args.length));}
      command.send(sender,"reload-usage",java.util.Map.of());return true;
    });
    getServer().getPluginManager().registerEvents(command,this);getServer().getPluginManager().registerEvents(new TeamPvpListener(this),this);getServer().getPluginManager().registerEvents(gui,this);
    if(getServer().getPluginManager().getPlugin("PlaceholderAPI")!=null){expansion=new TeamExpansion(this);expansion.register();}
  }

  private void registerCrewCommand(){
    if(crewCommand!=null){crewCommand.unregister(Bukkit.getCommandMap());crewCommand=null;}
    if(!getConfig().getBoolean("custom-command.enabled",true))return;
    String name=getConfig().getString("custom-command.command","teams").trim().toLowerCase(java.util.Locale.ROOT);
    if(name.isBlank())name="teams";
    Object aliasesValue=getConfig().get("custom-command.aliases","team");
    List<String> configuredAliases;
    if(aliasesValue instanceof List<?> values){configuredAliases=values.stream().map(String::valueOf).map(String::trim).filter(value->!value.isEmpty()).map(value->value.toLowerCase(java.util.Locale.ROOT)).toList();}
    else{String value=String.valueOf(aliasesValue);configuredAliases=value.isBlank()?List.of():Arrays.stream(value.split(",")).map(String::trim).filter(alias->!alias.isEmpty()).map(alias->alias.toLowerCase(java.util.Locale.ROOT)).toList();}
    // Always expose both historical command names. Configured names remain supported too.
    java.util.LinkedHashSet<String> aliasSet=new java.util.LinkedHashSet<>();
    aliasSet.add("team");aliasSet.add("teams");aliasSet.addAll(configuredAliases);aliasSet.remove(name);
    List<String> aliases=List.copyOf(aliasSet);
    crewCommand=new Command(name,"Create and manage your crew.","/"+name,aliases){
      @Override public boolean execute(CommandSender sender,String label,String[] args){return command.onCommand(sender,this,label,args);}
      @Override public List<String> tabComplete(CommandSender sender,String alias,String[] args,org.bukkit.Location location){return command.onTabComplete(sender,this,alias,args);}
    };
    Bukkit.getCommandMap().register(getDescription().getName().toLowerCase(),crewCommand);
  }

  @Override public void onDisable(){if(crewCommand!=null)crewCommand.unregister(Bukkit.getCommandMap());if(expansion!=null)expansion.unregister();}
  private void reloadOverig(){overig=YamlConfiguration.loadConfiguration(new File(getDataFolder(),"overig.yml"));}
  public YamlConfiguration overig(){return overig;}
  public TeamStore teams(){return teams;}
  public TeamCommand command(){return command;}
  public TeamGui gui(){return gui;}
}
