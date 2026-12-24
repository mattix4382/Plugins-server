package org.bukkit.inventory; public class ItemStack implements Cloneable {
 public static ItemStack of(org.bukkit.Material m) { return null; }
 public static ItemStack of(org.bukkit.Material m, int a) { return null; }
 public org.bukkit.Material getType() { return null; }
 public int getAmount() { return 0; } public void setAmount(int a) {}
 public org.bukkit.inventory.meta.ItemMeta getItemMeta() { return null; }
 public boolean setItemMeta(org.bukkit.inventory.meta.ItemMeta m) { return false; }
 public boolean isSimilar(ItemStack o) { return false; }
 public ItemStack clone() { return null; }
 public io.papermc.paper.persistence.PersistentDataContainerView getPersistentDataContainer() { return null; }  public byte[] serializeAsBytes(){return null;} public static ItemStack deserializeBytes(byte[] b){return null;}
}
