package org.bukkit.entity; public interface Player extends HumanEntity, org.bukkit.command.CommandSender, org.bukkit.OfflinePlayer { org.bukkit.Location getEyeLocation(); boolean isOnline();
 <E extends org.bukkit.BanEntry<?>> E ban(String reason, java.time.Duration d, String source, boolean kick);
 boolean hasMetadata(String k); void setDisplayName(String n); boolean isSneaking(); void playSound(org.bukkit.Location l, String s, float v, float p); void setPlayerListName(String n); }
