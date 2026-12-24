package it.negozio;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Sell Axe: colpisci (rompi) una chest/barile e vende quello che c'è dentro.
 * La chest NON si rompe. Dura 1 giorno, poi sparisce.
 * /sellaxe give <giocatore>  (console o op)
 */
final class SellAxe implements Listener {

    static final long DURATA_MS = 24L * 60 * 60 * 1000;
    private static final DateTimeFormatter FORMATO =
            DateTimeFormatter.ofPattern("dd/MM 'alle' HH:mm").withZone(ZoneId.of("Europe/Rome"));

    private final NegozioPlugin plugin;
    private final NamespacedKey chiave;

    SellAxe(NegozioPlugin plugin) {
        this.plugin = plugin;
        this.chiave = new NamespacedKey(plugin, "sellaxe_scade");
        // ogni 30 secondi tolgo le asce scadute
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) togliScadute(p, p.getInventory());
        }, 200L, 600L);
    }

    boolean comando(CommandSender sender, String[] args) {
        if (!sender.hasPermission("negozio.admin")) { sender.sendMessage("§cNon hai il permesso."); return true; }
        if (args.length < 2 || !args[0].equalsIgnoreCase("give")) { sender.sendMessage("§eUso: /sellaxe give <giocatore>"); return true; }
        Player t = Bukkit.getPlayerExact(args[1]);
        if (t == null) { sender.sendMessage("§cGiocatore non online."); return true; }
        for (org.bukkit.inventory.ItemStack r : t.getInventory().addItem(crea()).values()) t.getWorld().dropItemNaturally(t.getLocation(), r);
        t.sendMessage("§6✦ §fHai ricevuto la §6§lSell Axe§f! Dura §61 giorno§f.");
        sender.sendMessage("§aData la Sell Axe a " + t.getName() + ".");
        return true;
    }

    private ItemStack crea() {
        ItemStack i = ItemStack.of(Material.matchMaterial("netherite_axe"), 1);
        long scade = System.currentTimeMillis() + DURATA_MS;
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName("§6§lSell Axe");
        List<String> lore = new ArrayList<>();
        lore.add("§7Rompi una §fchest§7 o un §fbarile§7:");
        lore.add("§7vende tutto quello che c'è dentro.");
        lore.add("§7La chest §anon si rompe§7.");
        lore.add("");
        lore.add("§7Scade il §f" + FORMATO.format(Instant.ofEpochMilli(scade)));
        lore.add("§8Dopo 1 giorno si distrugge da sola");
        meta.setLore(lore);
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(chiave, PersistentDataType.LONG, scade);
        i.setItemMeta(meta);
        return i;
    }

    /** 0 = non è una sell axe, altrimenti quando scade */
    private long scadenza(ItemStack i) {
        if (i == null || i.getType() == Material.AIR) return 0;
        ItemMeta m = i.getItemMeta();
        if (m == null) return 0;
        Long s = m.getPersistentDataContainer().get(chiave, PersistentDataType.LONG);
        return s == null ? 0 : s;
    }

    private void togliScadute(Player p, Inventory inv) {
        ItemStack[] c = inv.getContents();
        long ora = System.currentTimeMillis();
        for (int s = 0; s < c.length; s++) {
            long sc = scadenza(c[s]);
            if (sc != 0 && ora >= sc) {
                inv.setItem(s, null);
                p.sendMessage("§6✦ §7La tua §6§lSell Axe §7è scaduta.");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRompi(BlockBreakEvent e) {
        Player p = e.getPlayer();
        long sc = scadenza(p.getInventory().getItemInMainHand());
        if (sc == 0) return;
        Block b = e.getBlock();
        String tipo = b.getType().name();
        if (!tipo.equals("CHEST") && !tipo.equals("TRAPPED_CHEST") && !tipo.equals("BARREL")) return;
        e.setCancelled(true); // la chest resta
        if (System.currentTimeMillis() >= sc) { togliScadute(p, p.getInventory()); return; }
        BlockState st = b.getState();
        if (!(st instanceof InventoryHolder h)) return;
        Inventory inv = h.getInventory();
        if (plugin.economiaPay() == null) { p.sendMessage("§cEconomia non disponibile."); return; }

        ItemStack[] c = inv.getContents();
        double lordo = 0;
        int pezzi = 0;
        for (int s = 0; s < c.length; s++) {
            ItemStack it = c[s];
            if (it == null || it.getType() == Material.AIR) continue;
            double prezzo = plugin.prezzoVendita(it);
            if (prezzo <= 0) continue;
            lordo += prezzo * it.getAmount();
            pezzi += it.getAmount();
            inv.setItem(s, null);
        }
        if (pezzi == 0) { p.sendMessage("§6✦ §7Niente da vendere in questa chest."); return; }
        double netto = NegozioPlugin.netto(lordo);
        plugin.economiaPay().depositPlayer(p, netto);
        NegozioPlugin.venduto(p, netto);
        plugin.pagaTassa(lordo - netto);
        p.sendMessage("§6✦ §fVenduti §e" + pezzi + " §foggetti per §a" + NegozioPlugin.soldi(netto) + " §7(tassa " + NegozioPlugin.TASSA_TXT + ")");
        try { p.playSound(p.getLocation(), "minecraft:entity.experience_orb.pickup", 1f, 1.2f); } catch (Throwable ignored) { }
    }
}
