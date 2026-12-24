package org.bukkit.plugin.java; public abstract class JavaPlugin implements org.bukkit.plugin.Plugin {
 public void onEnable() {} public void onDisable() {}
 public java.util.logging.Logger getLogger() { return null; }
 public org.bukkit.configuration.file.FileConfiguration getConfig() { return null; }
 public void saveDefaultConfig() {} public java.io.File getDataFolder() { return null; } public void saveResource(String p, boolean r) {} public void reloadConfig() {} public void saveConfig() {}
 public boolean onCommand(org.bukkit.command.CommandSender s, org.bukkit.command.Command c, String l, String[] a) { return false; }  public java.util.List<String> onTabComplete(org.bukkit.command.CommandSender s, org.bukkit.command.Command c, String l, String[] a) { return null; }  public final boolean isEnabled(){return true;}
}
