package it.orbital;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.Arrays;

/**
 * Orbital Cannon (stile Wemmbu): canna da pesca monouso.
 * Mira un blocco e usala (click destro): dopo un avviso dal cielo
 * cadono anelli di TNT a cerchi, dal centro verso fuori.
 *   /orbital give <giocatore>   (console o op)
 */
public final class OrbitalCannonPlugin extends JavaPlugin implements Listener {

    private static final int DISTANZA = 200;        // fin dove si può mirare
    private static final int[] RAGGI = {0, 4, 8, 12, 16, 20, 24}; // anelli (0 = centro)
    private static final double PASSO = 3.5;        // distanza fra le TNT sullo stesso anello
    private static final int ALTEZZA = 35;          // da quanto in alto cadono
    private NamespacedKey chiave, chiaveMini;
    private Particle avviso;

    @Override
    public void onEnable() {
        chiave = new NamespacedKey(this, "orbital");
        chiaveMini = new NamespacedKey(this, "orbital_mini");
        try { avviso = Particle.valueOf("END_ROD"); } catch (Throwable t) { avviso = null; }
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    ItemStack crea() {
        ItemStack i = ItemStack.of(Material.FISHING_ROD, 1);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName("§c§lOrbital Cannon");
        m.setLore(Arrays.asList("§7Mira un blocco e usa la canna:", "§7dal cielo cadono §ccerchi di TNT§7.", "§8Un solo utilizzo"));
        m.getPersistentDataContainer().set(chiave, PersistentDataType.INTEGER, 1);
        i.setItemMeta(m);
        return i;
    }

    ItemStack creaMini() {
        ItemStack i = ItemStack.of(Material.FISHING_ROD, 1);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName("§6§lMini Orbital");
        m.setLore(Arrays.asList("§7Mira un blocco e usa la canna:", "§7arrivano subito §68 TNT§7 sul punto.", "§8Un solo utilizzo"));
        m.getPersistentDataContainer().set(chiaveMini, PersistentDataType.INTEGER, 1);
        i.setItemMeta(m);
        return i;
    }

    private boolean eMini(ItemStack i) {
        if (i == null || i.getType() != Material.FISHING_ROD) return false;
        ItemMeta m = i.getItemMeta();
        return m != null && m.getPersistentDataContainer().get(chiaveMini, PersistentDataType.INTEGER) != null;
    }

    private boolean eOrbital(ItemStack i) {
        if (i == null || i.getType() != Material.FISHING_ROD) return false;
        ItemMeta m = i.getItemMeta();
        return m != null && m.getPersistentDataContainer().get(chiave, PersistentDataType.INTEGER) != null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("orbital.admin")) { sender.sendMessage("§cNon hai il permesso."); return true; }
        if (args.length < 2 || !args[0].equalsIgnoreCase("give")) { sender.sendMessage("§eUso: /orbital give <giocatore> [mini]"); return true; }
        Player t = Bukkit.getPlayerExact(args[1]);
        if (t == null) { sender.sendMessage("§cGiocatore non online."); return true; }
        if (args.length >= 3 && args[2].equalsIgnoreCase("mini")) {
            for (ItemStack r : t.getInventory().addItem(creaMini()).values()) t.getWorld().dropItemNaturally(t.getLocation(), r);
            t.sendMessage("§6✦ §fHai ricevuto un §6§lMini Orbital§f! Mira e usa la canna.");
            sender.sendMessage("§aDato il Mini Orbital a " + t.getName() + ".");
            return true;
        }
        for (ItemStack r : t.getInventory().addItem(crea()).values()) t.getWorld().dropItemNaturally(t.getLocation(), r);
        t.sendMessage("§c✦ §fHai ricevuto un §c§lOrbital Cannon§f! Mira e usa la canna.");
        sender.sendMessage("§aDato l'Orbital Cannon a " + t.getName() + ".");
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUsa(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        ItemStack i = e.getItem();
        boolean mini = eMini(i);
        if (!mini && !eOrbital(i)) return;
        e.setCancelled(true); // niente lancio dell'amo
        Player p = e.getPlayer();
        Block b = p.getTargetBlockExact(DISTANZA);
        if (b == null) { p.sendMessage("§cMira un blocco (massimo " + DISTANZA + " blocchi)."); return; }
        // monouso: tolgo la canna
        if (i.getAmount() > 1) i.setAmount(i.getAmount() - 1); else p.getInventory().setItemInMainHand(null);
        if (mini) lanciaMini(p, b.getWorld(), b.getX(), b.getY(), b.getZ());
        else lancia(p, b.getWorld(), b.getX(), b.getY(), b.getZ());
    }

    /** mini orbital: 8 TNT subito sul punto mirato */
    private void lanciaMini(Player p, World w, int cx, int cy, int cz) {
        Location centro = new Location(w, cx + 0.5, cy + 1, cz + 0.5);
        getLogger().info(p.getName() + " ha usato il Mini Orbital a " + w.getName() + " " + cx + " " + cy + " " + cz);
        w.playSound(centro, "minecraft:entity.tnt.primed", 3f, 0.8f);
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * 2 * k / 8;
            Location l = centro.clone().add(Math.cos(a) * 1.2, 0.2, Math.sin(a) * 1.2);
            Entity ent = w.spawnEntity(l, EntityType.TNT);
            if (ent instanceof TNTPrimed tnt) { tnt.setFuseTicks(8); tnt.setVelocity(new Vector(0, 0, 0)); }
        }
    }

    private void lancia(Player p, World w, int cx, int cy, int cz) {
        Location centro = new Location(w, cx + 0.5, cy + 1, cz + 0.5);
        getLogger().info(p.getName() + " ha usato l'Orbital Cannon a " + w.getName() + " " + cx + " " + cy + " " + cz);
        p.sendMessage("§c§lOrbital Cannon §7in arrivo...");
        w.playSound(centro, "minecraft:block.beacon.activate", 4f, 0.6f);
        // 2 secondi di avviso: colonna di luce dal cielo + cerchio esterno
        for (int t = 0; t < 40; t += 4) {
            final int tick = t;
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (avviso == null) return;
                for (int y = 0; y < ALTEZZA; y += 2) w.spawnParticle(avviso, new Location(w, cx + 0.5, cy + 1 + y, cz + 0.5), 2, 0.1, 0.1, 0.1, 0);
                int r = RAGGI[RAGGI.length - 1];
                for (int k = 0; k < 48; k++) {
                    double a = Math.PI * 2 * k / 48;
                    w.spawnParticle(avviso, new Location(w, cx + 0.5 + Math.cos(a) * r, cy + 1.2, cz + 0.5 + Math.sin(a) * r), 1, 0, 0, 0, 0);
                }
                if (tick % 12 == 0) w.playSound(centro, "minecraft:block.note_block.bell", 4f, 0.5f + tick / 40f);
            }, t);
        }
        // poi gli anelli, dal centro verso fuori
        for (int n = 0; n < RAGGI.length; n++) {
            final int r = RAGGI[n];
            Bukkit.getScheduler().runTaskLater(this, () -> {
                w.playSound(centro, "minecraft:entity.generic.explode", 3f, 0.5f);
                int punti = r == 0 ? 1 : (int) Math.round(Math.PI * 2 * r / PASSO);
                for (int k = 0; k < punti; k++) {
                    double a = Math.PI * 2 * k / punti;
                    int x = (int) Math.floor(cx + 0.5 + Math.cos(a) * r);
                    int z = (int) Math.floor(cz + 0.5 + Math.sin(a) * r);
                    int terra = w.getHighestBlockYAt(x, z);
                    Location l = new Location(w, x + 0.5, Math.max(terra, cy) + ALTEZZA, z + 0.5);
                    Entity ent = w.spawnEntity(l, EntityType.TNT);
                    if (ent instanceof TNTPrimed tnt) {
                        tnt.setFuseTicks(r == 0 ? 50 : 45);
                        tnt.setVelocity(new Vector(0, -2.5, 0));
                    }
                }
            }, 40 + n * 6L);
        }
    }
}
