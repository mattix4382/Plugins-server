package it.duelli;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tutti i kit dei duel. raggio = metà del pavimento (bordo = raggio*2+1). */
public enum Kit {
    CLASSICO("Classico", "iron_sword", "Armatura di diamante, spada, arco e mele d'oro", "grass_block", 26, 12, 600),
    SPADA("Spada", "diamond_sword", "Solo spada e armatura: vince chi sa combattere", "grass_block", 24, 9, 300),
    SOUP("Soup", "mushroom_stew", "Click destro sulla zuppa = +3,5 cuori subito", "grass_block", 24, 10, 600),
    SUMO("Sumo", "slime_ball", "Spingi l'altro giu dalla piattaforma!", "quartz_block", 7, 2, 180),
    NODEBUFF("NoDebuff", "splash_potion", "Pozioni di cura splash, perle e spada", "grass_block", 26, 11, 600),
    BATTLE_RUSH("Battle Rush", "shears", "Spingi giu l'altro ed entra nel suo portale! Nessun danno, la lana sparisce", "grass_block", 26, 18, 600),
    BRIDGE("The Bridge", "blue_terracotta", "Ponte 1x20 nel vuoto: attraversa e segna 3 volte nel portale nemico", "grass_block", 26, 18, 900),
    ORBITAL("Orbital Fight", "fishing_rod", "Mira con la canna: 8 TNT ogni secondo! Inventario pieno di totem", "grass_block", 22, 14, 600),
    GAPPLE("Gapple", "golden_apple", "Tante mele d'oro e mele incantate", "grass_block", 26, 12, 600),
    CRYSTAL("Crystal", "end_crystal", "Piazza gigante di un castello: cristalli, ancore (si scava fino a 50 blocchi), totem", "stone_bricks", 36, 16, 600),
    MACE("Mace", "mace", "Mazza, cariche di vento e netherite", "grass_block", 24, 12, 600),
    MACE_ELYTRA("Mace Elytra", "elytra", "Elytra, razzi e mazza", "grass_block", 30, 18, 600),
    MACE_SPEAR("Mace Spear", "netherite_spear", "Lancia, mazza e cariche di vento", "grass_block", 24, 12, 600),
    BEDWARS("BedWars 1v1", "red_bed", "Rompi il letto nemico, poi uccidilo!", "grass_block", 38, 26, 900),
    COBWEB("Cobweb", "cobweb", "Ragnatele, spada e secchio d'acqua", "grass_block", 18, 10, 600),
    UHC("UHC", "lava_bucket", "Niente rigenerazione naturale! Lava, acqua e blocchi", "grass_block", 24, 14, 600),
    ARCO("Arco", "bow", "Solo arco infinito", "grass_block", 24, 16, 600),
    COMBO("Boxe PK", "stick", "Pugni e vita infinita: vince chi fa 100 colpi", "quartz_block", 10, 4, 300),
    COMBO18("Combo", "diamond_sword", "Combo stile 1.8: niente ricarica dei colpi! Vince chi rompe l'armatura e uccide", "grass_block", 24, 10, 600),
    ASCIA_SCUDO("Ascia e Scudo", "shield", "Ascia, spada e scudo: rompi lo scudo con l'ascia!", "grass_block", 24, 10, 600);

    public final String nome, icona, descrizione, pavimento;
    public final int raggio, distanza, durataSecondi;

    Kit(String nome, String icona, String descrizione, String pavimento, int raggio, int distanza, int durataSecondi) {
        this.nome = nome; this.icona = icona; this.descrizione = descrizione; this.pavimento = pavimento;
        this.raggio = raggio; this.distanza = distanza; this.durataSecondi = durataSecondi;
    }

    public boolean bedwars() { return this == BEDWARS; }
    public boolean combo() { return this == COMBO; }
    /** combo stile 1.8: niente ricarica, colpi velocissimi, l'armatura si consuma */
    public boolean combo18() { return this == COMBO18; }
    public boolean senzaRigenerazione() { return this == UHC || this == SOUP; }
    public boolean sumo() { return this == SUMO; }
    public boolean soup() { return this == SOUP; }
    /** Battle Rush: niente danno, lana che sparisce, 1 portale = vittoria */
    public boolean rush() { return this == BATTLE_RUSH; }
    /** The Bridge: danno normale, 3 punti per vincere */
    public boolean bridge() { return this == BRIDGE; }
    /** Orbital Fight: canna mini orbital, 5 totem, vince chi uccide */
    public boolean orbital() { return this == ORBITAL; }
    /** kit con le due isole e i portali */
    public boolean portali() { return this == BATTLE_RUSH || this == BRIDGE; }

    public ItemStack iconaMenu() {
        ItemStack i = it(icona, 1);
        if (i == null) i = it("iron_sword", 1);
        ItemMeta m = i.getItemMeta();
        if (m != null) {
            m.displayName(dritto(Component.text(nome, NamedTextColor.GOLD)));
            List<Component> lore = new ArrayList<>();
            lore.add(dritto(Component.text(descrizione, NamedTextColor.GRAY)));
            lore.add(dritto(Component.text("Clicca per sfidare!", NamedTextColor.GREEN)));
            m.lore(lore);
            i.setItemMeta(m);
        }
        return i;
    }

    /** Dà il kit al giocatore. squadraA = rosso, altrimenti blu (serve per BedWars). */
    public void dai(Player p, boolean squadraA) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        switch (this) {
            case CLASSICO -> {
                armatura(inv, "diamond", "protection:2");
                metti(inv, 0, u(it("diamond_sword", 1, "sharpness:2")));
                metti(inv, 1, u(it("bow", 1, "power:2")));
                metti(inv, 2, it("golden_apple", 6));
                metti(inv, 3, it("cooked_beef", 32));
                metti(inv, 8, it("arrow", 32));
            }
            case CRYSTAL -> {
                inv.setHelmet(it("netherite_helmet", 1, "protection:4", "unbreaking:3", "mending:1"));
                inv.setChestplate(it("netherite_chestplate", 1, "protection:4", "unbreaking:3", "mending:1"));
                inv.setLeggings(it("netherite_leggings", 1, "blast_protection:4", "unbreaking:3", "mending:1"));
                inv.setBoots(it("netherite_boots", 1, "protection:4", "feather_falling:4", "unbreaking:3", "mending:1"));
                inv.setItemInOffHand(it("totem_of_undying", 1));
                metti(inv, 0, it("netherite_sword", 1, "sharpness:5", "unbreaking:3", "mending:1"));
                metti(inv, 1, it("end_crystal", 64));
                metti(inv, 2, it("obsidian", 64));
                metti(inv, 3, it("respawn_anchor", 32));
                metti(inv, 4, it("glowstone", 64));
                metti(inv, 5, it("ender_pearl", 16));
                metti(inv, 6, it("golden_apple", 64));
                metti(inv, 7, it("experience_bottle", 64));
                metti(inv, 8, it("totem_of_undying", 1));
                for (int s = 9; s <= 15; s++) metti(inv, s, it("totem_of_undying", 1));
                // 2 ricariche complete dell'hotbar
                int s = 16;
                for (int volta = 0; volta < 2; volta++) {
                    metti(inv, s++, it("end_crystal", 64));
                    metti(inv, s++, it("obsidian", 64));
                    metti(inv, s++, it("respawn_anchor", 32));
                    metti(inv, s++, it("glowstone", 64));
                    metti(inv, s++, it("ender_pearl", 16));
                    metti(inv, s++, it("golden_apple", 64));
                    metti(inv, s++, it("experience_bottle", 64));
                }
                metti(inv, s, it("netherite_pickaxe", 1, "efficiency:5", "unbreaking:3", "mending:1"));
            }
            case MACE -> {
                armatura(inv, "netherite", "protection:4");
                inv.setBoots(u(it("netherite_boots", 1, "protection:4", "feather_falling:4")));
                metti(inv, 0, u(it("mace", 1, "density:5", "wind_burst:3", "unbreaking:3")));
                metti(inv, 1, u(it("netherite_sword", 1, "sharpness:5")));
                metti(inv, 2, it("wind_charge", 64));
                metti(inv, 3, it("ender_pearl", 16));
                metti(inv, 4, it("golden_apple", 32));
                metti(inv, 5, u(it("mace", 1, "breach:4", "unbreaking:3")));
                metti(inv, 8, it("cooked_beef", 32));
                metti(inv, 9, it("wind_charge", 64));
                metti(inv, 10, it("wind_charge", 64));
                for (int s = 11; s <= 13; s++) metti(inv, s, it("ender_pearl", 16));
                inv.setItemInOffHand(it("totem_of_undying", 1));
                metti(inv, 6, it("totem_of_undying", 1));
                metti(inv, 7, u(it("elytra", 1)));
                metti(inv, 14, it("firework_rocket", 4));
            }
            case MACE_ELYTRA -> {
                inv.setHelmet(u(it("netherite_helmet", 1, "protection:4")));
                inv.setChestplate(u(it("elytra", 1, "unbreaking:3")));
                inv.setLeggings(u(it("netherite_leggings", 1, "protection:4")));
                inv.setBoots(u(it("netherite_boots", 1, "protection:4", "feather_falling:4")));
                metti(inv, 0, u(it("mace", 1, "density:5", "wind_burst:3")));
                metti(inv, 1, it("firework_rocket", 64));
                metti(inv, 2, it("wind_charge", 64));
                metti(inv, 3, u(it("netherite_sword", 1, "sharpness:5")));
                metti(inv, 4, it("ender_pearl", 16));
                metti(inv, 5, it("golden_apple", 32));
                metti(inv, 6, u(it("netherite_chestplate", 1, "protection:4")));
                metti(inv, 9, it("firework_rocket", 64));
            }
            case MACE_SPEAR -> {
                armatura(inv, "netherite", "protection:4");
                inv.setBoots(u(it("netherite_boots", 1, "protection:4", "feather_falling:4")));
                ItemStack lancia = it("netherite_spear", 1, "sharpness:5", "lunge:3");
                if (lancia == null) lancia = it("trident", 1, "impaling:5", "loyalty:3");
                metti(inv, 0, u(lancia));
                metti(inv, 1, u(it("mace", 1, "density:5", "wind_burst:1")));
                metti(inv, 2, it("wind_charge", 64));
                metti(inv, 3, u(it("netherite_sword", 1, "sharpness:5")));
                metti(inv, 4, it("ender_pearl", 16));
                metti(inv, 5, it("golden_apple", 16));
                metti(inv, 8, it("cooked_beef", 64));
                for (int s = 9; s <= 11; s++) metti(inv, s, it("wind_charge", 64));
                for (int s = 12; s <= 14; s++) metti(inv, s, it("ender_pearl", 16));
            }
            case BEDWARS -> {
                int colore = squadraA ? 0xB02E26 : 0x3C44AA;
                inv.setHelmet(pelle("leather_helmet", colore));
                inv.setChestplate(pelle("leather_chestplate", colore));
                inv.setLeggings(pelle("leather_leggings", colore));
                inv.setBoots(pelle("leather_boots", colore));
                String lana = squadraA ? "red_wool" : "blue_wool";
                metti(inv, 0, u(it("wooden_sword", 1)));
                metti(inv, 1, it(lana, 64));
                metti(inv, 2, u(it("shears", 1)));
                metti(inv, 3, u(it("wooden_axe", 1, "efficiency:1")));
                metti(inv, 4, it("golden_apple", 2));
                metti(inv, 9, it(lana, 64));
                metti(inv, 10, it(lana, 64));
            }
            case COBWEB -> {
                armatura(inv, "diamond", "protection:3");
                metti(inv, 0, u(it("diamond_sword", 1, "sharpness:3")));
                metti(inv, 1, it("cobweb", 64));
                metti(inv, 2, it("water_bucket", 1));
                metti(inv, 3, it("golden_apple", 8));
                metti(inv, 4, it("ender_pearl", 4));
                metti(inv, 8, it("cooked_beef", 32));
            }
            case GAPPLE -> {
                armatura(inv, "diamond", "protection:4");
                metti(inv, 0, u(it("diamond_sword", 1, "sharpness:5")));
                metti(inv, 1, it("enchanted_golden_apple", 16));
                metti(inv, 2, it("golden_apple", 64));
                metti(inv, 3, it("ender_pearl", 8));
                metti(inv, 8, it("cooked_beef", 32));
            }
            case UHC -> {
                inv.setHelmet(u(it("diamond_helmet", 1, "protection:2")));
                inv.setChestplate(u(it("diamond_chestplate", 1, "protection:2")));
                inv.setLeggings(u(it("iron_leggings", 1, "protection:2")));
                inv.setBoots(u(it("diamond_boots", 1, "protection:2")));
                metti(inv, 0, u(it("diamond_sword", 1, "sharpness:3")));
                metti(inv, 1, u(it("bow", 1, "power:2")));
                metti(inv, 2, it("lava_bucket", 1));
                metti(inv, 3, it("water_bucket", 1));
                metti(inv, 4, it("golden_apple", 6));
                metti(inv, 5, it("cobblestone", 64));
                metti(inv, 6, u(it("diamond_axe", 1)));
                metti(inv, 7, it("lava_bucket", 1));
                metti(inv, 8, it("water_bucket", 1));
                metti(inv, 9, it("arrow", 32));
                metti(inv, 10, it("oak_planks", 64));
                metti(inv, 11, u(it("diamond_pickaxe", 1)));
                metti(inv, 12, it("cooked_beef", 32));
            }
            case ARCO -> {
                armatura(inv, "iron", null);
                metti(inv, 0, u(it("bow", 1, "power:3", "infinity:1")));
                metti(inv, 1, it("golden_apple", 4));
                metti(inv, 9, it("arrow", 1));
            }
            case SPADA -> {
                armatura(inv, "diamond", "protection:2");
                metti(inv, 0, u(it("diamond_sword", 1, "sharpness:3")));
                metti(inv, 8, it("cooked_beef", 64));
            }
            case SOUP -> {
                armatura(inv, "iron", "protection:1");
                metti(inv, 0, u(it("diamond_sword", 1, "sharpness:1")));
                for (int s = 1; s < 36; s++) metti(inv, s, it("mushroom_stew", 1));
            }
            case SUMO -> { /* a mani nude */ }
            case NODEBUFF -> {
                armatura(inv, "diamond", "protection:2");
                metti(inv, 0, u(it("diamond_sword", 1, "sharpness:3", "fire_aspect:2")));
                metti(inv, 1, it("ender_pearl", 16));
                metti(inv, 2, pozione("potion", "STRONG_SWIFTNESS"));
                metti(inv, 3, pozione("potion", "LONG_FIRE_RESISTANCE"));
                metti(inv, 8, it("cooked_beef", 64));
                for (int s = 4; s <= 7; s++) metti(inv, s, pozione("splash_potion", "STRONG_HEALING"));
                metti(inv, 9, pozione("potion", "STRONG_SWIFTNESS"));
                metti(inv, 10, pozione("potion", "STRONG_SWIFTNESS"));
                for (int s = 11; s < 36; s++) metti(inv, s, pozione("splash_potion", "STRONG_HEALING"));
            }
            case BRIDGE -> {
                int colore = squadraA ? 0xB02E26 : 0x3C44AA;
                inv.setHelmet(pelle("leather_helmet", colore));
                inv.setChestplate(pelle("leather_chestplate", colore));
                inv.setLeggings(pelle("leather_leggings", colore));
                inv.setBoots(pelle("leather_boots", colore));
                metti(inv, 0, u(it("wooden_sword", 1)));
                metti(inv, 1, u(it("bow", 1, "infinity:1")));
                metti(inv, 2, it("golden_apple", 3));
                String blocco = squadraA ? "red_wool" : "blue_wool";
                metti(inv, 3, it(blocco, 64));
                metti(inv, 4, it(blocco, 64));
                metti(inv, 8, it("arrow", 1));
            }
            case ORBITAL -> {
                armatura(inv, "diamond", "unbreaking:3");
                ItemStack canna = it("fishing_rod", 1);
                if (canna != null) {
                    ItemMeta cm = canna.getItemMeta();
                    if (cm != null) {
                        cm.displayName(dritto(Component.text("Mini Orbital", NamedTextColor.GOLD)));
                        cm.lore(List.of(dritto(Component.text("Mira e usa: 8 TNT subito", NamedTextColor.GRAY))));
                        canna.setItemMeta(cm);
                    }
                }
                metti(inv, 0, canna);
                inv.setItemInOffHand(it("totem_of_undying", 1));
                for (int s = 1; s < 36; s++) metti(inv, s, it("totem_of_undying", 1)); // inventario pieno di totem
            }
            case BATTLE_RUSH -> {
                int colore = squadraA ? 0xB02E26 : 0x3C44AA;
                inv.setHelmet(pelle("leather_helmet", colore));
                inv.setChestplate(pelle("leather_chestplate", colore));
                inv.setLeggings(pelle("leather_leggings", colore));
                inv.setBoots(pelle("leather_boots", colore));
                String lana = squadraA ? "red_wool" : "blue_wool";
                // slot 0 vuoto = pugni
                metti(inv, 1, u(it("shears", 1)));
                metti(inv, 2, it(lana, 64));
                metti(inv, 3, it(lana, 64));
                metti(inv, 4, it(lana, 64));
            }
            case COMBO -> { /* solo pugni */ }
            case COMBO18 -> {
                armatura(inv, "diamond", "protection:3");
                inv.setHelmet(it("diamond_helmet", 1, "protection:3", "unbreaking:1"));
                inv.setChestplate(it("diamond_chestplate", 1, "protection:3", "unbreaking:1"));
                inv.setLeggings(it("diamond_leggings", 1, "protection:3", "unbreaking:1"));
                inv.setBoots(it("diamond_boots", 1, "protection:3", "unbreaking:1"));
                metti(inv, 0, u(it("diamond_sword", 1)));
                metti(inv, 1, it("ender_pearl", 5));
                metti(inv, 2, it("golden_apple", 10));
                metti(inv, 3, pozione("potion", "STRONG_SWIFTNESS"));
                metti(inv, 4, pozione("potion", "STRONG_SWIFTNESS"));
                metti(inv, 5, pozione("potion", "STRONG_STRENGTH"));
                metti(inv, 6, pozione("potion", "STRONG_STRENGTH"));
            }
            case ASCIA_SCUDO -> {
                armatura(inv, "diamond", "protection:2");
                metti(inv, 0, u(it("diamond_axe", 1, "sharpness:1")));
                metti(inv, 1, u(it("diamond_sword", 1, "sharpness:1")));
                metti(inv, 2, it("golden_apple", 8));
                metti(inv, 3, u(it("bow", 1, "power:1")));
                metti(inv, 8, it("cooked_beef", 32));
                metti(inv, 9, it("arrow", 16));
                inv.setItemInOffHand(u(it("shield", 1)));
            }
        }
        p.updateInventory();
    }

    // ---------- utilità ----------

    static Component dritto(Component c) {
        try { Component r = c.decoration(TextDecoration.ITALIC, false); return r != null ? r : c; } catch (Throwable t) { return c; }
    }

    private static final Map<String, Enchantment> INCANTI = new HashMap<>();

    static Enchantment incanto(String chiave) {
        if (INCANTI.containsKey(chiave)) return INCANTI.get(chiave);
        Object r = null;
        NamespacedKey key = NamespacedKey.minecraft(chiave);
        try {
            Class<?> reg = Class.forName("org.bukkit.Registry");
            Object en = reg.getField("ENCHANTMENT").get(null);
            r = reg.getMethod("get", NamespacedKey.class).invoke(en, key);
        } catch (Throwable ignored) { }
        if (r == null) {
            try {
                Class<?> ra = Class.forName("io.papermc.paper.registry.RegistryAccess");
                Object acc = ra.getMethod("registryAccess").invoke(null);
                Class<?> rk = Class.forName("io.papermc.paper.registry.RegistryKey");
                Object ek = rk.getField("ENCHANTMENT").get(null);
                Object reg = ra.getMethod("getRegistry", rk).invoke(acc, ek);
                r = Class.forName("org.bukkit.Registry").getMethod("get", NamespacedKey.class).invoke(reg, key);
            } catch (Throwable ignored) { }
        }
        Enchantment e = (r instanceof Enchantment) ? (Enchantment) r : null;
        INCANTI.put(chiave, e);
        return e;
    }

    static ItemStack it(String materiale, int quanti, String... incanti) {
        Material m = Material.matchMaterial(materiale);
        if (m == null) return null;
        ItemStack i = ItemStack.of(m, quanti);
        for (String s : incanti) {
            if (s == null) continue;
            String[] p = s.split(":");
            Enchantment e = incanto(p[0]);
            if (e != null) {
                try { i.addUnsafeEnchantment(e, Integer.parseInt(p[1])); } catch (Throwable ignored) { }
            }
        }
        return i;
    }

    /** Rende l'oggetto indistruttibile. */
    /** pozione (anche splash) del tipo dato, es. STRONG_HEALING */
    static ItemStack pozione(String materiale, String tipo) {
        ItemStack i = it(materiale, 1);
        if (i == null) return null;
        try {
            ItemMeta m = i.getItemMeta();
            if (m instanceof org.bukkit.inventory.meta.PotionMeta pm) {
                pm.setBasePotionType(org.bukkit.potion.PotionType.valueOf(tipo));
                i.setItemMeta(pm);
            }
        } catch (Throwable ignored) { }
        return i;
    }

    static ItemStack u(ItemStack i) {
        if (i == null) return null;
        ItemMeta m = i.getItemMeta();
        if (m != null) { m.setUnbreakable(true); i.setItemMeta(m); }
        return i;
    }

    static ItemStack pelle(String materiale, int rgb) {
        ItemStack i = it(materiale, 1);
        if (i == null) return null;
        ItemMeta m = i.getItemMeta();
        if (m instanceof LeatherArmorMeta lm) lm.setColor(Color.fromRGB(rgb));
        if (m != null) { m.setUnbreakable(true); i.setItemMeta(m); }
        return i;
    }

    static void armatura(PlayerInventory inv, String tipo, String incanto) {
        inv.setHelmet(u(it(tipo + "_helmet", 1, incanto)));
        inv.setChestplate(u(it(tipo + "_chestplate", 1, incanto)));
        inv.setLeggings(u(it(tipo + "_leggings", 1, incanto)));
        inv.setBoots(u(it(tipo + "_boots", 1, incanto)));
    }

    static void metti(PlayerInventory inv, int slot, ItemStack i) {
        if (i != null) inv.setItem(slot, i);
    }
}
