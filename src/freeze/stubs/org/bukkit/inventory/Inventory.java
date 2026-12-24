package org.bukkit.inventory; public interface Inventory {
 java.util.HashMap<Integer, ItemStack> addItem(ItemStack... items);
 ItemStack[] getContents(); void setItem(int i, ItemStack s); }
