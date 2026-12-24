package it.comandi;

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import java.io.File;
import java.lang.reflect.Method;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.sign.Side;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

public final class Comandi extends org.bukkit.plugin.java.JavaPlugin implements Listener {
    private static final String[] NOSTRI = {"help", "menu", "setting", "settings"};
    private Scelte scelte;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        scelte = new Scelte(new File(getDataFolder(), "impostazioni.properties"));
        Bukkit.getPluginManager().registerEvents(this, this);
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null)
            try { new Segnaposto(scelte).register(); } catch (Throwable t) { getLogger().warning("PlaceholderAPI non collegato: " + t); }
        // i nostri vincono su quelli degli altri plugin, quando tutti sono partiti
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                Map<String, Command> m = Bukkit.getCommandMap().getKnownCommands();
                for (String n : NOSTRI) m.put(n, getCommand(n.equals("settings") ? "setting" : n));
                for (Player p : Bukkit.getOnlinePlayers()) p.updateCommands();
            } catch (Throwable t) { getLogger().warning("comandi: " + t); }
        }, 25L);
    }

    private static boolean staff(Player p) {
        return p.isOp() || p.getName().equalsIgnoreCase("Mattix4382") || p.getName().equalsIgnoreCase("_D4NYY_");
    }

    /** solo Mattix4382 e _D4NYY_, nemmeno gli altri op */
    private static boolean capo(Player p) {
        return p.getName().equalsIgnoreCase("Mattix4382") || p.getName().equalsIgnoreCase("_D4NYY_");
    }

    // ================= /clearfloor =================
    /** toglie oggetti, palline di xp e frecce piantate in tutti i mondi, tranne i duel in corso */
    private void clearfloor(Player p) {
        if (!capo(p)) { p.sendMessage("§cComando sconosciuto. §7Scrivi §e/help"); return; }
        int oggetti = 0, xp = 0, frecce = 0;
        for (World w : Bukkit.getWorlds()) {
            if (w.getName().startsWith("duelli")) continue;
            // 32767 = oggetto finto che non si puo' raccogliere (decorazioni dei plugin)
            for (Item i : new ArrayList<>(w.getEntitiesByClass(Item.class)))
                if (i.getPickupDelay() < 32767) { i.remove(); oggetti++; }
            for (ExperienceOrb o : new ArrayList<>(w.getEntitiesByClass(ExperienceOrb.class))) { o.remove(); xp++; }
            for (AbstractArrow f : new ArrayList<>(w.getEntitiesByClass(AbstractArrow.class)))
                if (!(f instanceof Trident) && f.isInBlock()) { f.remove(); frecce++; }
        }
        p.sendMessage("§aPulito! §7Tolti §f" + oggetti + " §7oggetti, §f" + xp + " §7palline di xp e §f" + frecce + " §7frecce.");
        getLogger().info(p.getName() + " ha usato /clearfloor: " + oggetti + " oggetti, " + xp + " xp, " + frecce + " frecce");
    }

    // ================= lista e suggerimenti =================
    @EventHandler(priority = EventPriority.HIGH)
    public void onTab(AsyncTabCompleteEvent e) {
        if (!(e.getSender() instanceof Player p)) return;
        boolean st = staff(p);
        List<String> nomi = new ArrayList<>();
        // chi e' in vanish non compare agli altri
        for (Player o : Bukkit.getOnlinePlayers()) if (o != p && (st || !o.hasMetadata("vanished"))) nomi.add(o.getName());
        List<String> r = Regole.suggerisci(e.getBuffer(), st, nomi);
        if (r == null) return;
        e.setCompletions(new ArrayList<>(r));
        e.setHandled(true);
    }

    /** i giocatori normali vedono solo i comandi di /help */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLista(PlayerCommandSendEvent e) {
        Player p = e.getPlayer();
        if (!capo(p)) e.getCommands().removeIf(c -> c.equals("clearfloor") || c.equals("comandi:clearfloor"));
        if (staff(p)) return;
        e.getCommands().removeIf(c -> !Elenco.daVedere(c) || !puo(p, c));
    }

    /** il comando esiste sul server e il giocatore lo puo usare */
    private static boolean puo(Player p, String nome) {
        if (nome.equals("sb")) return true; // e' di TAB, che non lo registra
        try {
            Command c = Bukkit.getCommandMap().getKnownCommands().get(nome);
            if (c == null) return false;
            // Essentials non dice al server i suoi permessi: si chiedono a mano
            if (c instanceof PluginIdentifiableCommand pc && pc.getPlugin().getName().equals("Essentials"))
                return p.hasPermission("essentials." + c.getName().toLowerCase(Locale.ROOT));
            return c.testPermissionSilent(p);
        } catch (Throwable t) { return true; }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onComando(PlayerCommandPreprocessEvent e) {
        String riga = e.getMessage();
        if (riga.length() < 2) return;
        Player p = e.getPlayer();
        String c = Scelte.nome(riga);
        String[] a = riga.trim().split("\\s+");
        switch (c) {
            case "help", "ehelp", "aiuto", "?" -> { e.setCancelled(true); help(p, a.length > 1 ? a[1] : "1"); return; }
            case "menu" -> { e.setCancelled(true); menu(p); return; }
            case "setting", "settings", "impostazioni" -> { e.setCancelled(true); setting(p); return; }
            case "plugins", "pl", "version", "ver", "about", "icanhasbukkit" -> {
                if (!staff(p)) { e.setCancelled(true); p.sendMessage("§cComando sconosciuto. §7Scrivi §e/help"); }
                return;
            }
            default -> { }
        }
        // comando segreto: solo per Mattix, per tutti gli altri risulta sconosciuto
        if (c.equals("mojab") && p.getName().equalsIgnoreCase("Mattix4382")) { e.setCancelled(true); regear(p); return; }
        String[] r = Scelte.richiesta(riga);
        if (r == null) return;
        Player t = Bukkit.getPlayerExact(r[1]);
        if (t == null || t == p || (t.hasMetadata("vanished") && !staff(p))) return;
        if (!scelte.accesa(r[0], t.getUniqueId())) {
            e.setCancelled(true);
            p.sendMessage("§f" + t.getName() + " §cha spento " + switch (r[0]) { case "msg" -> "i messaggi privati."; case "tpa" -> "le richieste di tpa."; case "duel" -> "le sfide a duel."; default -> "gli inviti."; });
        } else if (r[0].equals("msg") && scelte.accesa("suono", t.getUniqueId())) suono(t, "minecraft:block.note_block.pling");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) { return List.of(); }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Solo in gioco."); return true; }
        switch (c.getName().toLowerCase(Locale.ROOT)) {
            case "help" -> help(p, a.length > 0 ? a[0] : "1");
            case "menu" -> menu(p);
            case "setting" -> setting(p);
            case "clearfloor" -> clearfloor(p);
            default -> { if (staff(p)) p.performCommand("suspect"); else p.sendMessage("§cNon hai il permesso."); }
        }
        return true;
    }

    // ================= /mojab =================
    private void regear(Player p) {
        Location l = p.getLocation();
        World w = l.getWorld();
        if (w.getName().startsWith("duelli") || w.getName().equals("afk")) { p.sendMessage("§cQui no."); return; }
        try {
            int bx = l.getBlockX(), by = l.getBlockY(), bz = l.getBlockZ();
            List<Regear.Pezzo> pezzi = Regear.pezzi(Regear.giri(l.getYaw()));
            Map<Regear.Pezzo, BlockData> dati = new HashMap<>();
            for (Regear.Pezzo z : pezzi) {
                dati.put(z, Bukkit.createBlockData(z.blocco())); // se un blocco e' sbagliato si ferma qui, prima di toccare il mondo
                if (z.y() >= 0) continue;
                // sopra ogni pezzo di pavimento servono 6 blocchi liberi; il pavimento prende il posto del terreno
                Block terra = w.getBlockAt(bx + z.x(), by - 1, bz + z.z());
                if (terra.getState() instanceof InventoryHolder || terra.getType().name().equals("BEDROCK")) { p.sendMessage("§cPer terra c'è un contenitore o bedrock: spostati un po'."); return; }
                for (int y = 0; y < 6; y++) {
                    Block b = w.getBlockAt(bx + z.x(), by + y, bz + z.z());
                    if (!b.getType().isAir() && (!b.isPassable() || b.isLiquid() || b.getState() instanceof InventoryHolder)) {
                        p.sendMessage("§cNon c'è spazio: davanti a te servono 12 blocchi di larghezza, 9 di profondità e 6 di altezza liberi. §7(blocca: " + b.getType().name().toLowerCase(Locale.ROOT) + " a " + b.getX() + " " + b.getY() + " " + b.getZ() + ")");
                        return;
                    }
                }
            }
            for (Regear.Pezzo z : pezzi) if (z.y() < 0) for (int y = 0; y < 6; y++) { // via erba e fiori
                Block b = w.getBlockAt(bx + z.x(), by + y, bz + z.z());
                if (!b.getType().isAir()) b.setType(Material.AIR, false);
            }
            for (Regear.Pezzo z : pezzi) {
                Block b = w.getBlockAt(bx + z.x(), by + z.y(), bz + z.z());
                b.setBlockData(dati.get(z), false); // senza aggiornamenti: la redstone non parte da sola
                if (z.cartello() != null && b.getState() instanceof Sign s) {
                    for (int i = 0; i < 4; i++) s.getSide(Side.FRONT).line(i, Component.text(z.cartello()[i]));
                    s.setWaxed(true);
                    s.update(true, false);
                }
            }
            p.sendMessage("§aAuto regear pronto! §7Segui i cartelli per le shulker, i pezzi di armatura nei 4 dispenser.");
            suono(p, "minecraft:entity.player.levelup");
        } catch (Throwable t) { getLogger().warning("mojab: " + t); p.sendMessage("§cErrore: " + t.getMessage()); }
    }

    // ================= /help =================
    private void help(Player p, String quale) {
        int n = 1;
        try { n = Integer.parseInt(quale); } catch (NumberFormatException ignored) { }
        int tot = Elenco.SEZIONI.size();
        n = Math.max(1, Math.min(tot, n));
        Elenco.Sezione s = Elenco.SEZIONI.get(n - 1);
        p.sendMessage("");
        riga(p, "<gradient:#E0AAFF:#9D4EDD><bold>" + s.titolo().toUpperCase(Locale.ROOT) + "</bold></gradient> <dark_gray>(" + n + "/" + tot + ")");
        for (Elenco.Voce v : s.voci()) {
            if (!puo(p, v.nome())) continue;
            riga(p, "<click:suggest_command:'/" + v.nome() + " '><hover:show_text:'<gray>Clicca per scriverlo'><#E0AAFF>/" + v.uso().replace("<", "\\<") + "</#E0AAFF> <dark_gray>»</dark_gray> <gray>" + v.cosa() + "</gray></hover></click>");
        }
        StringBuilder b = new StringBuilder("<dark_gray>Pagine:</dark_gray>");
        for (int i = 1; i <= tot; i++) {
            String t = Elenco.SEZIONI.get(i - 1).titolo();
            b.append(i == n ? " <#FFC23D><bold>" + t + "</bold></#FFC23D>" : " <click:run_command:'/help " + i + "'><hover:show_text:'<gray>/help " + i + "'><gray>" + t + "</gray></hover></click>");
            if (i < tot) b.append(" <dark_gray>|</dark_gray>");
        }
        riga(p, b.toString());
    }

    private void riga(Player p, String mm) {
        try { p.sendMessage(MiniMessage.miniMessage().deserialize(mm)); }
        catch (Throwable t) { p.sendMessage(mm.replace("\\<", "\u0001").replaceAll("<[^>]*>", "").replace('\u0001', '<')); }
    }

    // ================= menu a finestra =================
    private static final class Finestra implements InventoryHolder {
        final boolean setting; Inventory inv;
        final Map<Integer, String> azioni = new HashMap<>();
        Finestra(boolean setting) { this.setting = setting; }
        @Override public Inventory getInventory() { return inv; }
    }

    private static Component t(String s) { return Component.text(s).decoration(TextDecoration.ITALIC, false); }

    private static ItemStack oggetto(String materiale, String nome, String... righe) {
        Material m = Material.matchMaterial(materiale);
        if (m == null) m = Material.matchMaterial("PAPER");
        ItemStack i = ItemStack.of(m, 1);
        ItemMeta x = i.getItemMeta();
        x.displayName(t(nome));
        List<Component> l = new ArrayList<>();
        for (String r : righe) l.add(t(r));
        x.lore(l);
        i.setItemMeta(x);
        return i;
    }

    private static Finestra finestra(boolean setting, String titolo) {
        Finestra f = new Finestra(setting);
        f.inv = Bukkit.createInventory(f, 45, Component.text(titolo));
        for (int i = 0; i < 45; i++) {
            boolean bordo = i < 9 || i > 35 || i % 9 == 0 || i % 9 == 8;
            f.inv.setItem(i, oggetto(bordo ? (i % 2 == 0 ? "PURPLE_STAINED_GLASS_PANE" : "BLACK_STAINED_GLASS_PANE") : "GRAY_STAINED_GLASS_PANE", " "));
        }
        return f;
    }

    private void menu(Player p) {
        Finestra f = finestra(false, "§5§lEclipse §8Menu");
        voce(p, f, 10, "EMERALD", "§a§lShop", "Compra oggetti", "shop");
        voce(p, f, 11, "HOPPER", "§a§lVendi", "Vendi i tuoi oggetti", "sell");
        voce(p, f, 12, "GOLD_INGOT", "§6§lAsta", "Compra e vendi con gli altri", "ah");
        voce(p, f, 13, "WRITABLE_BOOK", "§6§lOrdini", "Paga chi ti porta gli oggetti", "order");
        voce(p, f, 14, "GOLD_BLOCK", "§6§lPiù ricchi", "La classifica dei soldi", "baltop");
        voce(p, f, 15, "SKELETON_SKULL", "§c§lTaglie", "Le taglie sui giocatori", "bounty");
        voce(p, f, 16, "CHEST", "§e§lKit", "I tuoi kit", "kit");
        voce(p, f, 19, "ENDER_PEARL", "§b§lRtp", "Vai in un posto a caso", "rtp");
        voce(p, f, 20, "NETHER_STAR", "§b§lSpawn", "Torna allo spawn", "spawn");
        voce(p, f, 21, "RED_BED", "§b§lHome", "Le tue case", "homelist");
        voce(p, f, 22, "CLOCK", "§6§lZona AFK", "$20k ogni ora", "afk");
        voce(p, f, 23, "DIAMOND_SWORD", "§c§lDuel", "Sfida un giocatore", "duel");
        voce(p, f, 24, "WHITE_BANNER", "§d§lTeam", "Crea o gestisci il tuo team", "team");
        voce(p, f, 25, "ENDER_CHEST", "§5§lEnder chest", "Apri la tua ender chest", "ec");
        voce(p, f, 30, "COMPARATOR", "§f§lImpostazioni", "Chat, tpa, mob, night vision...", "setting");
        voce(p, f, 31, "BOOK", "§f§lComandi", "Tutti i comandi spiegati", "help");
        voce(p, f, 32, "LIGHT_BLUE_DYE", "§9§lDiscord", "Collega il tuo account", "collega");
        p.openInventory(f.inv);
    }

    private static void voce(Player p, Finestra f, int slot, String mat, String nome, String cosa, String cmd) {
        if (!puo(p, cmd)) return;
        f.inv.setItem(slot, oggetto(mat, nome, "§7" + cosa, "", "§8/" + cmd));
        f.azioni.put(slot, cmd);
    }

    // ================= /setting =================
    private static final String[][] VOCI = { // slot, chiave, icona, nome, spiegazione
        {"11", "chat", "PAPER", "Chat", "I messaggi degli altri in chat"},
        {"12", "msg", "WRITABLE_BOOK", "Messaggi privati", "Gli altri ti possono scrivere /msg"},
        {"13", "suono", "NOTE_BLOCK", "Suono messaggi", "Un suono quando ti scrivono in privato"},
        {"14", "tpa", "ENDER_PEARL", "Richieste tpa", "Gli altri ti possono mandare /tpa"},
        {"15", "duel", "DIAMOND_SWORD", "Sfide a duel", "Gli altri ti possono sfidare"},
        {"20", "inviti", "WHITE_BANNER", "Inviti team e party", "Gli altri ti possono invitare"},
        {"21", "mob", "ZOMBIE_HEAD", "Mostri vicino a te", "Spento: niente mostri attorno a te"},
        {"22", "nv", "GOLDEN_CARROT", "Night vision", "Vedi bene anche al buio"},
        {"23", "tabella", "OAK_SIGN", "Tabella a destra", "Soldi, grado, shards, ping..."},
    };
    /** le righe della tabella e del tab: le legge TAB con %comandi_<chiave>% (si/no) */
    private static final String[][] RIGHE = {
        {"10", "r-nome", "NAME_TAG", "Nome", "Il tuo nome nella tabella"},
        {"11", "r-grado", "GOLDEN_HELMET", "Grado", "Il tuo grado nella tabella"},
        {"12", "r-soldi", "GOLD_INGOT", "Soldi", "I tuoi soldi nella tabella"},
        {"13", "r-shards", "AMETHYST_SHARD", "Shards", "Le tue shards nella tabella e nel tab"},
        {"14", "r-online", "PLAYER_HEAD", "Online", "Quanti giocatori ci sono"},
        {"15", "r-ping", "REDSTONE_TORCH", "Ping", "Il tuo ping nella tabella"},
        {"16", "r-ora", "CLOCK", "Ora", "L'ora nella tabella"},
        {"22", "r-numeri", "REPEATER", "Numeri nel tab", "Il ping di fianco ai nomi (tasto TAB)"},
    };

    private void setting(Player p) {
        Finestra f = finestra(true, "§5§lEclipse §8Impostazioni");
        for (String[] v : VOCI) disegna(p, f, v);
        f.inv.setItem(24, oggetto("ITEM_FRAME", "§e§lScegli le righe", "§7Cosa vedere nella tabella e nel tab:", "§7nome, grado, soldi, shards, ping...", "", "§8Clicca per aprire"));
        f.azioni.put(24, "righe");
        f.inv.setItem(31, oggetto("ARROW", "§7Torna al menu"));
        f.azioni.put(31, "menu");
        p.openInventory(f.inv);
    }

    private void righe(Player p) {
        Finestra f = finestra(true, "§5§lEclipse §8Tabella e tab");
        for (String[] v : RIGHE) disegna(p, f, v);
        f.inv.setItem(31, oggetto("ARROW", "§7Torna alle impostazioni"));
        f.azioni.put(31, "indietro");
        p.openInventory(f.inv);
    }

    private void disegna(Player p, Finestra f, String[] v) {
        boolean on = accesa(p, v[1]);
        int slot = Integer.parseInt(v[0]);
        f.inv.setItem(slot, oggetto(v[2], (on ? "§a§l" : "§c§l") + v[3], "§7" + v[4], "", on ? "§a● Acceso" : "§c● Spento", "§8Clicca per cambiare"));
        f.azioni.put(slot, v[1]);
    }

    private boolean accesa(Player p, String k) {
        String id = p.getUniqueId().toString();
        return switch (k) {
            case "mob" -> !comodita("mobspawn-off").contains(id);
            case "nv" -> comodita("nightvision").contains(id);
            default -> scelte.accesa(k, p.getUniqueId());
        };
    }

    private static List<String> comodita(String k) {
        Plugin c = Bukkit.getPluginManager().getPlugin("Comodita");
        return c == null ? List.of() : c.getConfig().getStringList(k);
    }

    private void cambia(Player p, String k) {
        boolean nuova = !accesa(p, k);
        switch (k) {
            case "mob" -> p.performCommand("comodita:mobspawn " + (nuova ? "on" : "off"));
            case "nv" -> p.performCommand("comodita:nv");
            default -> {
                scelte.metti(k, p.getUniqueId(), nuova);
                if (k.equals("tabella")) tabella(p, nuova);
            }
        }
    }

    /** TAB: accende o spegne la tabella (non si ricorda la scelta da solo, ci pensiamo noi all'ingresso) */
    private void tabella(Player p, boolean on) {
        try {
            Plugin tab = Bukkit.getPluginManager().getPlugin("TAB");
            if (tab == null) return;
            ClassLoader cl = tab.getClass().getClassLoader();
            Class<?> api = Class.forName("me.neznamy.tab.api.TabAPI", true, cl);
            Object a = api.getMethod("getInstance").invoke(null);
            Object g = api.getMethod("getPlayer", UUID.class).invoke(a, p.getUniqueId());
            Object m = api.getMethod("getScoreboardManager").invoke(a);
            if (g == null || m == null) return;
            Class<?> tp = Class.forName("me.neznamy.tab.api.TabPlayer", true, cl);
            Method x = Class.forName("me.neznamy.tab.api.scoreboard.ScoreboardManager", true, cl).getMethod("setScoreboardVisible", tp, boolean.class, boolean.class);
            x.invoke(m, g, on, false);
        } catch (Throwable t) { getLogger().warning("tabella: " + t); }
    }

    @EventHandler
    public void entra(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!scelte.accesa("tabella", p.getUniqueId()))
            Bukkit.getScheduler().runTaskLater(this, () -> { if (p.isOnline()) tabella(p, false); }, 60L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void chat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        try { e.getRecipients().removeIf(o -> o != p && !scelte.accesa("chat", o.getUniqueId())); } catch (UnsupportedOperationException ignored) { }
        if (!scelte.accesa("chat", p.getUniqueId())) p.sendMessage("§7Hai la chat spenta: non vedi le risposte. §8(/setting)");
    }

    @EventHandler
    public void clic(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Finestra f)) return;
        e.setCancelled(true);
        String az = f.azioni.get(e.getRawSlot());
        if (az == null || !(e.getWhoClicked() instanceof Player p)) return;
        suono(p, "minecraft:ui.button.click");
        if (f.setting && !az.equals("menu")) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (az.equals("righe")) { righe(p); return; }
                if (az.equals("indietro")) { setting(p); return; }
                cambia(p, az);
                for (String[] v : RIGHE) if (v[1].equals(az)) disegna(p, f, v);
                for (String[] v : VOCI) if (v[1].equals(az)) disegna(p, f, v);
            });
            return;
        }
        Bukkit.getScheduler().runTask(this, () -> { p.closeInventory(); p.chat("/" + az); });
    }

    @EventHandler
    public void trascina(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Finestra) e.setCancelled(true); }

    private static void suono(Player p, String s) { try { p.playSound(p.getLocation(), s, 0.6f, 1f); } catch (Throwable ignored) { } }
}
