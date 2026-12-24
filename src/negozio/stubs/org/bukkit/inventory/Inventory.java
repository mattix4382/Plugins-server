package org.bukkit.inventory; public interface Inventory {
 java.util.HashMap<Integer, ItemStack> addItem(ItemStack... items);
 java.util.HashMap<Integer, ItemStack> removeItem(ItemStack... items);
 ItemStack[] getContents(); int firstEmpty(); void setItem(int i, ItemStack s); InventoryHolder getHolder(); int getSize(); void clear(); }
