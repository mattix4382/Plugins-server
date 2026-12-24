package org.bukkit; import java.util.*; public final class Bukkit {
 public static org.bukkit.scheduler.BukkitScheduler getScheduler(){return null;}
 public static org.bukkit.plugin.PluginManager getPluginManager(){return null;}
 public static org.bukkit.plugin.ServicesManager getServicesManager(){return null;}
 public static org.bukkit.entity.Player getPlayer(UUID u){return null;}
 public static org.bukkit.entity.Player getPlayerExact(String n){return null;}
 public static Collection<? extends org.bukkit.entity.Player> getOnlinePlayers(){return null;}
 public static World getWorld(String n){return null;} public static boolean dispatchCommand(org.bukkit.command.CommandSender s,String c){return false;} public static org.bukkit.command.CommandSender getConsoleSender(){return null;}
 public static List<World> getWorlds(){return null;}
 public static World createWorld(WorldCreator c){return null;}
 public static WorldBorder createWorldBorder(){return null;}
 public static org.bukkit.inventory.Inventory createInventory(org.bukkit.inventory.InventoryHolder h, int s, net.kyori.adventure.text.Component t){return null;}
 public static org.bukkit.block.data.BlockData createBlockData(String d){return null;}  public static OfflinePlayer[] getOfflinePlayers(){return null;}  public static OfflinePlayer getOfflinePlayer(java.util.UUID u){return null;} public static OfflinePlayer getOfflinePlayer(String n){return null;} public static java.util.logging.Logger getLogger(){return null;} }