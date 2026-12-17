package it.negozio;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;

public final class NegozioPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    // Un oggetto del negozio
    private static final class Offerta {
        final Material material; final double compra; final double vendi; final int slot;
        // solo per gli oggetti speciali (dati da un altro plugin con un comando)
        String nome, comando, permesso; boolean console; List<String> descrizione = new ArrayList<>();
        Offerta(Material m, double c, double v, int s) { material = m; compra = c; vendi = v; slot = s; }
        boolean speciale() { return comando != null; }
    }

    // Serve a riconoscere il nostro menu
    private static final class MenuNegozio implements InventoryHolder {
        Inventory inv;
        public Inventory getInventory() { return inv; }
    }

    // Menu di /sellgui
    private static final class MenuVendita implements InventoryHolder {
        Inventory inv;
        public Inventory getInventory() { return inv; }
    }

    private Economy economy;
    private Ordini ordini;
    Economy economia() { return economy; }
    private final List<Offerta> offerte = new ArrayList<>();
    private String titolo = "Negozio";
    private int righe = 3;
    private final Map<Material, Double> prezziVendita = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        aggiornaConfig();
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp != null) economy = rsp.getProvider();
        if (economy == null) {
            getLogger().severe("Vault o un plugin di soldi (Essentials) non trovato: il negozio non puo funzionare.");
        }
        carica();
        Bukkit.getPluginManager().registerEvents(this, this);
        ordini = new Ordini(this);
        Bukkit.getPluginManager().registerEvents(ordini, this);
    }

    // Aggiorna da solo un config.yml vecchio (versione 1) aggiungendo il totem.
    // Lo fa una volta sola: se poi togli il totem a mano, non torna.
    private void aggiornaConfig() {
        int v = getConfig().getInt("versione-config");
        if (v >= 5) return;
        if (v >= 3) {
            aggiungiPiccone();
            getConfig().set("versione-config", 5);
            saveConfig();
            return;
        }
        if (v < 2 && !getConfig().contains("oggetti.totem_of_undying")) {
            getConfig().set("oggetti.totem_of_undying.compra", 400);
            getConfig().set("oggetti.totem_of_undying.vendi", 100);
            getLogger().info("Aggiunto il totem al negozio.");
        }
        if (!getConfig().contains("oggetti.firework_rocket")) {
            getConfig().set("oggetti.firework_rocket.compra", 200);
            getConfig().set("oggetti.firework_rocket.vendi", 20);
            getLogger().info("Aggiunti i fuochi d'artificio al negozio.");
        }
        aggiungiPiccone();
        getConfig().set("versione-config", 5);
        saveConfig();
    }

    private void aggiungiPiccone() {
        getConfig().set("speciali.piccone_3x3", null); // vecchio piccone del plugin Pickaxe3x3
        if (!getConfig().contains("speciali.shard_3x3")) {
            getConfig().set("speciali.shard_3x3.icona", "diamond_pickaxe");
            getConfig().set("speciali.shard_3x3.nome", "&d&lShard Pickaxe 3x3");
            getConfig().set("speciali.shard_3x3.descrizione", java.util.Arrays.asList("&7Scava 3x3 blocchi alla volta", "&7Dura &d24 ore&7, poi si distrugge"));
            getConfig().set("speciali.shard_3x3.compra", 25000);
            getConfig().set("speciali.shard_3x3.comando", "shardpickaxe give {player} 3");
            getConfig().set("speciali.shard_3x3.console", true);
        }
        if (!getConfig().contains("speciali.shard_5x5")) {
            getConfig().set("speciali.shard_5x5.icona", "netherite_pickaxe");
            getConfig().set("speciali.shard_5x5.nome", "&d&lShard Pickaxe 5x5");
            getConfig().set("speciali.shard_5x5.descrizione", java.util.Arrays.asList("&7Scava 5x5 blocchi alla volta", "&7Dura &d24 ore&7, poi si distrugge"));
            getConfig().set("speciali.shard_5x5.compra", 50000);
            getConfig().set("speciali.shard_5x5.comando", "shardpickaxe give {player} 5");
            getConfig().set("speciali.shard_5x5.console", true);
        }
        getLogger().info("Shard Pickaxe 3x3 e 5x5 aggiunti al negozio.");
    }

    private void carica() {
        offerte.clear();
        String t = getConfig().getString("titolo");
        titolo = t == null ? "Negozio" : t.replace('&', '§');
        ConfigurationSection sez = getConfig().getConfigurationSection("oggetti");
        if (sez == null) return;
        int i = 0;
        for (String nome : sez.getKeys(false)) {
            Material m = Material.matchMaterial(nome);
            if (m == null) {
                getLogger().warning("Oggetto sconosciuto nel config: " + nome);
                continue;
            }
            // menu compatto: 9 oggetti per riga, senza bordo
            int slot = i;
            offerte.add(new Offerta(m, sez.getDouble(nome + ".compra"), sez.getDouble(nome + ".vendi"), slot));
            i++;
        }
        ConfigurationSection spec = getConfig().getConfigurationSection("speciali");
        if (spec != null) for (String chiave : spec.getKeys(false)) {
            Material m = Material.matchMaterial(String.valueOf(spec.getString(chiave + ".icona")));
            String cmd = spec.getString(chiave + ".comando");
            if (m == null || cmd == null) { getLogger().warning("Oggetto speciale non valido: " + chiave); continue; }
            int slot = i;
            Offerta o = new Offerta(m, spec.getDouble(chiave + ".compra"), -1, slot);
            o.comando = cmd.startsWith("/") ? cmd.substring(1) : cmd;
            o.permesso = spec.getString(chiave + ".permesso");
            o.console = "true".equalsIgnoreCase(String.valueOf(spec.getString(chiave + ".console")));
            String n = spec.getString(chiave + ".nome");
            o.nome = n == null ? null : n.replace('&', '§');
            for (String r : spec.getStringList(chiave + ".descrizione")) o.descrizione.add(r.replace('&', '§'));
            offerte.add(o);
            i++;
        }
        caricaPrezziVendita();
        righe = Math.min(6, Math.max(1, (i + 8) / 9));
    }

    private void caricaPrezziVendita() {
        prezziVendita.clear();
        File f = new File(getDataFolder(), "prezzi-vendita.yml");
        if (!f.exists()) saveResource("prezzi-vendita.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        if (y.getInt("versione-prezzi") < 3) {
            // nuovi prezzi (farm stile DonutSMP): tengo una copia dei vecchi
            File vecchio = new File(getDataFolder(), "prezzi-vendita-vecchio.yml");
            if (vecchio.exists()) vecchio.delete();
            f.renameTo(vecchio);
            saveResource("prezzi-vendita.yml", true);
            y = YamlConfiguration.loadConfiguration(f);
            getLogger().info("Prezzi di vendita aggiornati (i vecchi sono in prezzi-vendita-vecchio.yml).");
        }
        ConfigurationSection sez = y.getConfigurationSection("prezzi");
        if (sez == null) return;
        for (String nome : sez.getKeys(false)) {
            Material m = Material.matchMaterial(nome);
            double v = sez.getDouble(nome);
            if (m != null && v > 0) prezziVendita.put(m, v);
        }
        getLogger().info("Prezzi di vendita caricati: " + prezziVendita.size() + " oggetti.");
    }

    static String soldi(double v) {
        if (v == Math.floor(v)) return String.format("%,d", (long) v).replace(',', '.') + "$";
        return String.format("%.2f", v) + "$";
    }

    private void apri(Player p) {
        MenuNegozio holder = new MenuNegozio();
        Inventory inv = Bukkit.createInventory(holder, righe * 9, titolo);
        holder.inv = inv;
        for (Offerta o : offerte) {
            if (o.slot >= righe * 9) continue;
            ItemStack icona = ItemStack.of(o.material);
            ItemMeta meta = icona.getItemMeta();
            List<String> lore = new ArrayList<>();
            if (o.nome != null) meta.setDisplayName(o.nome);
            lore.addAll(o.descrizione);
            if (!lore.isEmpty()) lore.add("");
            boolean stack = o.compra >= 0 && !o.speciale() && o.material.getMaxStackSize() > 1;
            if (o.compra >= 0) {
                lore.add("§aClick sinistro: §fcompra 1 §7(" + soldi(o.compra) + ")");
                if (stack) {
                    int max = o.material.getMaxStackSize();
                    lore.add("§aShift + Click sinistro: §fcompra " + max + " §7(" + soldi(o.compra * max) + ")");
                }
            }
            if (o.vendi >= 0) {
                lore.add("§cClick destro: §fvendi 1 §7(" + soldi(o.vendi) + ")");
                lore.add("§cShift + Click destro: §fvendi tutti");
            }
            meta.setLore(lore);
            icona.setItemMeta(meta);
            inv.setItem(o.slot, icona);
        }
        p.openInventory(inv);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("negozio.admin")) {
                sender.sendMessage("§cNon hai il permesso.");
                return true;
            }
            reloadConfig();
            carica();
            sender.sendMessage("§aNegozio ricaricato (" + offerte.size() + " oggetti).");
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("§cQuesto comando si può usare solo in gioco.");
            return true;
        }
        if (economy == null) {
            p.sendMessage("§cIl negozio non è disponibile: manca il plugin dei soldi.");
            return true;
        }
        if (command.getName().equalsIgnoreCase("order")) return ordini.comando(p, args);
        if (command.getName().equalsIgnoreCase("worth")) {
            ItemStack h = p.getInventory().getItemInMainHand();
            if (h == null || h.getType() == Material.AIR) { p.sendMessage("§7Tieni in mano un oggetto per vedere quanto vale."); return true; }
            double v = prezzoVendita(h);
            if (v <= 0) { p.sendMessage("§cQuesto oggetto non si può vendere."); return true; }
            p.sendMessage("§d✦ §f" + Ordini.nome(h.getType()) + "§7: §a" + soldi(v) + " §7l'uno, §a" + soldi(v * h.getAmount()) + " §7per " + h.getAmount() + ". Vendi con §f/sellgui§7.");
            return true;
        }
        if (command.getName().equalsIgnoreCase("sellgui")) {
            MenuVendita h = new MenuVendita();
            Inventory inv = Bukkit.createInventory(h, 54, "§2§lVendi oggetti");
            h.inv = inv;
            p.openInventory(inv);
            p.sendMessage("§7Metti gli oggetti e chiudi il menu per venderli.");
            return true;
        }
        apri(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("order") && ordini != null) return ordini.suggerimenti(args);
        return new ArrayList<>();
    }

    // Mentre metti oggetti in /sellgui ti mostro quanto vale tutto (sopra la hotbar)
    private void totaleVendita(Player p, Inventory inv) {
        Bukkit.getScheduler().runTask(this, () -> {
            double tot = 0;
            for (ItemStack s : inv.getContents()) {
                if (s == null || s.getType() == Material.AIR) continue;
                double v = economy == null ? -1 : prezzoVendita(s);
                if (v > 0) tot += v * s.getAmount();
            }
            try { p.sendActionBar(net.kyori.adventure.text.Component.text("§7Valore: §a" + soldi(tot))); } catch (Throwable ignored) { }
        });
    }

    @EventHandler
    public void onClickVendita(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof MenuVendita && event.getWhoClicked() instanceof Player p)
            totaleVendita(p, event.getInventory());
    }

    @EventHandler
    public void onDragVendita(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuVendita && event.getWhoClicked() instanceof Player p)
            totaleVendita(p, event.getInventory());
    }

    // Prezzo di vendita di un oggetto, oppure -1 se non si vende.
    // Vale solo per oggetti normali (senza nome, incantesimi, ecc.) che sono nel negozio.
    private double prezzoVendita(ItemStack s) {
        if (s == null) return -1;
        for (Offerta o : offerte) {
            if (s.getType() != o.material) continue;
            // Oggetto del negozio: vale il prezzo "vendi" di config.yml
            return (o.vendi > 0 && eNormale(s, o.material)) ? o.vendi : -1;
        }
        Double v = prezziVendita.get(s.getType());
        if (v == null || !eNormale(s, s.getType())) return -1;
        return v;
    }

    // Confronta ignorando la grandezza dello stack (bigger-stack-size la cambia)
    static boolean eNormale(ItemStack s, Material m) {
        if (s == null || s.getType() != m) return false;
        ItemStack copia = s.clone();
        copia.setAmount(1);
        ItemMeta meta = copia.getItemMeta();
        if (meta != null && meta.hasMaxStackSize()) {
            meta.setMaxStackSize(null);
            copia.setItemMeta(meta);
        }
        return copia.isSimilar(ItemStack.of(m));
    }

    @EventHandler
    public void onChiudi(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuVendita)) return;
        if (!(event.getPlayer() instanceof Player p)) return;
        Inventory inv = event.getInventory();
        ItemStack[] cont = inv.getContents();
        double totale = 0;
        int venduti = 0;
        List<ItemStack> daRidare = new ArrayList<>();
        for (int i = 0; i < cont.length; i++) {
            ItemStack s = cont[i];
            if (s == null || s.getType() == Material.AIR) continue;
            double prezzo = economy == null ? -1 : prezzoVendita(s);
            if (prezzo > 0) {
                totale += prezzo * s.getAmount();
                venduti += s.getAmount();
            } else {
                daRidare.add(s);
            }
            inv.setItem(i, null);
        }
        if (totale > 0) {
            economy.depositPlayer(p, totale);
            p.sendMessage("§aHai venduto §f" + venduti + " §aoggetti per §f" + soldi(totale) + "§a.");
        }
        if (!daRidare.isEmpty()) {
            for (ItemStack s : daRidare) {
                for (ItemStack resto : p.getInventory().addItem(s).values()) {
                    p.getWorld().dropItemNaturally(p.getLocation(), resto);
                }
            }
            p.sendMessage("§eAlcuni oggetti non si possono vendere e ti sono stati ridati.");
        } else if (totale == 0) {
            p.sendMessage("§7Non hai venduto niente.");
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuNegozio) event.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuNegozio)) return;
        event.setCancelled(true); // nessuno può prendere o mettere oggetti nel menu
        if (!(event.getWhoClicked() instanceof Player p)) return;

        Offerta o = null;
        for (Offerta x : offerte) if (x.slot == event.getRawSlot()) { o = x; break; }
        if (o == null) return;

        if (event.isLeftClick()) {
            compra(p, o, event.isShiftClick());
        } else if (event.isRightClick()) {
            vendi(p, o, event.isShiftClick());
        }
    }

    private void compra(Player p, Offerta o, boolean stack) {
        if (o.compra < 0) {
            p.sendMessage("§cQuesto oggetto non si può comprare.");
            return;
        }
        int quanti = (stack && !o.speciale()) ? Math.max(1, o.material.getMaxStackSize()) : 1;
        double costo = o.compra * quanti;
        if (!economy.has(p, costo)) {
            p.sendMessage("§cNon hai abbastanza soldi. Ti servono §f" + soldi(costo) + "§c.");
            return;
        }
        if (!economy.withdrawPlayer(p, costo).transactionSuccess()) {
            p.sendMessage("§cPagamento non riuscito.");
            return;
        }
        if (o.speciale()) { compraSpeciale(p, o); return; }
        int avanzati = 0;
        for (ItemStack resto : p.getInventory().addItem(ItemStack.of(o.material, quanti)).values()) avanzati += resto.getAmount();
        if (avanzati > 0) economy.depositPlayer(p, o.compra * avanzati); // non ci stavano: ridò i soldi di quelli
        int presi = quanti - avanzati;
        if (presi <= 0) {
            p.sendMessage("§cHai l'inventario pieno! Non ti ho tolto soldi.");
            return;
        }
        p.sendMessage("§aHai comprato §f" + presi + " §aoggetti per §f" + soldi(o.compra * presi) + "§a."
                + (avanzati > 0 ? " §7(gli altri non ci stavano nell'inventario)" : ""));
    }

    // L'oggetto lo dà un altro plugin: eseguo il suo comando per il giocatore,
    // dandogli il permesso solo per quell'istante.
    private void compraSpeciale(Player p, Offerta o) {
        if (p.getInventory().firstEmpty() == -1) {
            economy.depositPlayer(p, o.compra);
            p.sendMessage("§cHai l'inventario pieno! Non ti ho tolto soldi.");
            return;
        }
        int prima = pieni(p);
        org.bukkit.permissions.PermissionAttachment att = null;
        boolean ok;
        try {
            if (o.permesso != null && !o.permesso.isEmpty()) {
                att = p.addAttachment(this);
                att.setPermission(o.permesso, true);
            }
            String cmd = o.comando.replace("{player}", p.getName());
            ok = o.console ? Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd) : Bukkit.dispatchCommand(p, cmd);
        } catch (Throwable t) {
            ok = false;
        } finally {
            if (att != null) try { p.removeAttachment(att); } catch (Throwable ignored) { }
        }
        if (!ok || pieni(p) <= prima) {
            economy.depositPlayer(p, o.compra);
            p.sendMessage("§cNon è stato possibile darti l'oggetto. Ti ho ridato i soldi.");
            return;
        }
        p.sendMessage("§aHai comprato " + (o.nome != null ? o.nome : "l'oggetto") + " §aper §f" + soldi(o.compra) + "§a.");
    }

    private static int pieni(Player p) {
        int n = 0;
        for (ItemStack x : p.getInventory().getContents()) if (x != null && x.getType() != Material.AIR) n++;
        return n;
    }

    private void vendi(Player p, Offerta o, boolean tutti) {
        if (o.vendi < 0) {
            p.sendMessage("§cQuesto oggetto non si può vendere.");
            return;
        }
        ItemStack[] cont = p.getInventory().getContents();
        int posseduti = 0;
        for (ItemStack x : cont) if (eNormale(x, o.material)) posseduti += x.getAmount();
        if (posseduti == 0) {
            p.sendMessage("§cNon hai questo oggetto da vendere.");
            return;
        }
        int daVendere = tutti ? posseduti : 1;
        int venduti = 0;
        for (int i = 0; i < cont.length && venduti < daVendere; i++) {
            ItemStack x = cont[i];
            if (!eNormale(x, o.material)) continue;
            int prendi = Math.min(x.getAmount(), daVendere - venduti);
            venduti += prendi;
            if (prendi == x.getAmount()) p.getInventory().setItem(i, null);
            else { x.setAmount(x.getAmount() - prendi); p.getInventory().setItem(i, x); }
        }
        if (venduti <= 0) return;
        double guadagno = venduti * o.vendi;
        economy.depositPlayer(p, guadagno);
        p.sendMessage("§aHai venduto §f" + venduti + " §aoggetti per §f" + soldi(guadagno) + "§a.");
    }
}
