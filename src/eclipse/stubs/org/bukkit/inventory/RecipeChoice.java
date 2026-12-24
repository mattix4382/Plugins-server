package org.bukkit.inventory; public interface RecipeChoice {
 class MaterialChoice implements RecipeChoice { public java.util.List<org.bukkit.Material> getChoices(){return null;} }
 class ExactChoice implements RecipeChoice { public java.util.List<ItemStack> getChoices(){return null;} } }
