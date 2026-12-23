package org.bukkit.inventory.meta; public interface ItemMeta extends org.bukkit.persistence.PersistentDataHolder {
 void setDisplayName(String n); void setLore(java.util.List<String> l);
 boolean hasMaxStackSize(); void setUnbreakable(boolean u); void setMaxStackSize(Integer max); boolean hasItemName(); String getItemName(); boolean hasDisplayName(); boolean hasLore(); java.util.Map<org.bukkit.enchantments.Enchantment,Integer> getEnchants(); }
