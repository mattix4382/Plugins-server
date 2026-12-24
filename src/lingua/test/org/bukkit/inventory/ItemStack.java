package org.bukkit.inventory; public class ItemStack implements Cloneable { public static ItemStack of(org.bukkit.Material m, int a){return new it.lingua.Tubo.Ogg(it.lingua.Tubo.meta(null,null));}
 public org.bukkit.Material getType(){return null;} public int getAmount(){return 0;} public boolean isEmpty(){return false;} public org.bukkit.inventory.meta.ItemMeta getItemMeta(){return null;}
 public boolean setItemMeta(org.bukkit.inventory.meta.ItemMeta m){return false;} public void addUnsafeEnchantment(org.bukkit.enchantments.Enchantment e,int l){}
 public byte[] serializeAsBytes(){return null;} public static ItemStack deserializeBytes(byte[] b){return null;} public ItemStack clone(){return null;}  public boolean hasItemMeta(){return false;} }
