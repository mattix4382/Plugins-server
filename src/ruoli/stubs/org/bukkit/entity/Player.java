package org.bukkit.entity; public interface Player extends HumanEntity, org.bukkit.command.CommandSender {
 <E extends org.bukkit.BanEntry<?>> E ban(String reason, java.time.Duration d, String source, boolean kick);
 void setDisplayName(String n); String getDisplayName(); void setPlayerListName(String n); }
