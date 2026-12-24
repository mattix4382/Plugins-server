package org.bukkit.event.inventory; public class InventoryClickEvent extends InventoryInteractEvent {
 public int getRawSlot(){return 0;} public org.bukkit.inventory.ItemStack getCurrentItem(){return null;} public boolean isLeftClick(){return false;} public boolean isRightClick(){return false;}
 public boolean isShiftClick(){return false;} public ClickType getClick(){return null;} }
