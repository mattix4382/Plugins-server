package org.bukkit.plugin.java; public abstract class JavaPlugin implements org.bukkit.plugin.Plugin {
 public java.io.File getDataFolder(){return null;} public void onEnable() {} public void onDisable() {}
 public boolean onCommand(org.bukkit.command.CommandSender s, org.bukkit.command.Command c, String l, String[] a) { return false; } }
