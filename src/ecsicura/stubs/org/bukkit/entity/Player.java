package org.bukkit.entity; public interface Player extends HumanEntity, org.bukkit.command.CommandSender, org.bukkit.OfflinePlayer {
 <E extends org.bukkit.BanEntry<?>> E ban(String reason, java.time.Duration d, String source, boolean kick);
 void setDisplayName(String n); boolean isSneaking(); void playSound(org.bukkit.Location l, String s, float v, float p); void setPlayerListName(String n);  org.bukkit.inventory.Inventory getEnderChest(); boolean isOp(); void saveData();
}
