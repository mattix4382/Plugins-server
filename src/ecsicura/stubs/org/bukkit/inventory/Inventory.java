package org.bukkit.inventory; public interface Inventory { void clear();
 java.util.HashMap<Integer, ItemStack> addItem(ItemStack... items);
 java.util.HashMap<Integer, ItemStack> removeItem(ItemStack... items);
 ItemStack[] getContents(); int firstEmpty(); void setItem(int i, ItemStack s); InventoryHolder getHolder(); int getSize(); ItemStack getItem(int i); org.bukkit.event.inventory.InventoryType getType();  java.util.List<org.bukkit.entity.HumanEntity> getViewers(); void setContents(ItemStack[] c);
}
