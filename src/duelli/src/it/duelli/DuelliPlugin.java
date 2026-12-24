package it.duelli;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.EntityType;
import org.bukkit.util.Vector;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.lang.reflect.Method;
import java.util.*;

public class DuelliPlugin extends JavaPlugin implements Listener {

    static final String MONDO = "duelli";
    static final int MAX_SLOT = 40;
    static final String P = "§6⚔ §8» §7";
    static final Set<String> COMANDI_OK = new HashSet<>(Arrays.asList(
            "duel", "duelli", "spec", "spectate", "train", "allenamento", "msg", "tell", "w", "whisper", "r", "reply", "m", "t"));
    /** orario fisso del mondo dei duel: tramonto */
    static final long TRAMONTO = 12300;

    private World mondo;
    private Salvataggio salvataggio;
    private Statistiche statistiche;
    private Soldi soldi;
    private final Map<UUID, Duello> inDuello = new HashMap<>();
    private final boolean[] slotOccupati = new boolean[MAX_SLOT];
    /** sfidato -> (sfidante -> richiesta) */
    private final Map<UUID, Map<UUID, Richiesta>> richieste = new HashMap<>();
    private final Set<UUID> tpPermesso = new HashSet<>();
    private final Set<UUID> rinascitaBedwars = new HashSet<>();
    /** chi sta aspettando i 3 secondi per rinascere (BedWars, The Bridge) */
    private final Set<UUID> inRinascita = new HashSet<>();
    private final Set<UUID> rinascitaBridge = new HashSet<>();
    /** chi sta guardando un duel con /spec */
    private final Map<UUID, Spettatore> spettatori = new HashMap<>();
    /** velocità e salto originali di chi è bloccato nel conto alla rovescia */
    private final Map<UUID, double[]> bloccati = new HashMap<>();

    static class Spettatore {
        final Duello duello; final Location prima; final GameMode modo;
        Spettatore(Duello d, Location prima, GameMode modo) { this.duello = d; this.prima = prima; this.modo = modo; }
    }

    static class Richiesta {
        final UUID da, a; final Kit kit; final double scommessa; final long quando = System.currentTimeMillis();
        /** squadra di chi sfida e squadra di chi riceve (2v2, 2v1, 1v2 o 1v1) */
        List<UUID> teamDa = new ArrayList<>(), teamA = new ArrayList<>();
        Richiesta(UUID da, UUID a, Kit kit, double scommessa) { this.da = da; this.a = a; this.kit = kit; this.scommessa = scommessa; }
    }

    /** party di 2 giocatori: il capo (primo) sfida, il compagno combatte con lui */
    static class Gruppo {
        final List<UUID> membri = new ArrayList<>();
        Gruppo(UUID capo) { membri.add(capo); }
        UUID capo() { return membri.get(0); }
    }
    private final Map<UUID, Gruppo> gruppoDi = new HashMap<>();
    /** invitato -> chi l'ha invitato */
    private final Map<UUID, UUID> invitiParty = new HashMap<>();
    /** chi ha lo scudo della difesa messo dal plugin */
    private final Set<UUID> conScudo = new HashSet<>();
    /** chi ha la velocità di attacco alzata (fast crystal) */
    private final Set<UUID> attaccoVeloce = new HashSet<>();

    static class MenuKit implements InventoryHolder {
        final UUID bersaglio; final double scommessa; Inventory inv;
        static final int[] SLOT = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
        MenuKit(UUID bersaglio, double scommessa) { this.bersaglio = bersaglio; this.scommessa = scommessa; }
        public Inventory getInventory() { return inv; }
    }

    static class Vuoto extends ChunkGenerator { }

    // ================== AVVIO ==================

    @Override
    public void onEnable() {
        salvataggio = new Salvataggio(getDataFolder());
        statistiche = new Statistiche(getDataFolder());
        try { soldi = new Soldi(); } catch (Throwable t) { soldi = null; }
        mondo = Bukkit.getWorld(MONDO);
        if (mondo == null) {
            try { mondo = Bukkit.createWorld(new WorldCreator(MONDO).generator(new Vuoto()).generateStructures(false)); }
            catch (Throwable t) { getLogger().severe("Impossibile creare il mondo dei duel: " + t); }
        }
        if (mondo != null) {
            regolaMondo();
            // ogni 10 secondi rimetto tramonto e cielo sereno (se le gamerule non bastano)
            Bukkit.getScheduler().runTaskTimer(this, this::regolaMondo, 200L, 200L);
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        if (mondo != null) pulisciVecchie();
        Bukkit.getScheduler().runTaskTimer(this, this::aggiornaDifesa, 20L, 2L);
        Bukkit.getScheduler().runTaskTimer(this, this::provaCoda, 60L, 40L);
        // chi è online con un salvataggio rimasto (es. dopo un crash) riceve indietro le sue cose
        for (Player p : Bukkit.getOnlinePlayers()) if (salvataggio.esiste(p.getUniqueId())) ripristinaQuandoVivo(p, 0);
        getLogger().info("Duelli attivo. Mondo arene: " + (mondo != null ? mondo.getName() : "NON DISPONIBILE"));
    }

    /** Nel mondo dei duel: sempre tramonto, mai pioggia né neve. */
    private void regolaMondo() {
        if (mondo == null) return;
        for (String g : new String[]{"doDaylightCycle", "advance_time", "doWeatherCycle", "advance_weather"}) gamerule(g, false);
        // quando muori nel duel non c'è la schermata "Rinasci"
        for (String g : new String[]{"doImmediateRespawn", "immediate_respawn"}) gamerule(g, true);
        try { mondo.setTime(TRAMONTO); } catch (Throwable ignored) { }
        try { mondo.setStorm(false); mondo.setThundering(false); } catch (Throwable ignored) { }
        try { mondo.setClearWeatherDuration(20 * 60 * 60); } catch (Throwable ignored) { }
    }

    private void gamerule(String nome, Object valore) {
        try {
            Class<?> gr = Class.forName("org.bukkit.GameRule");
            Object regola = gr.getMethod("getByName", String.class).invoke(null, nome);
            if (regola == null) return;
            for (Method m : mondo.getClass().getMethods()) {
                if (m.getName().equals("setGameRule") && m.getParameterCount() == 2) { m.invoke(mondo, regola, valore); return; }
            }
        } catch (Throwable ignored) { }
    }

    @Override
    public void onDisable() {
        for (UUID u : new HashSet<>(spettatori.keySet())) { Player s = Bukkit.getPlayer(u); if (s != null) esciSpec(s, false); }
        for (Duello d : new HashSet<>(inDuello.values())) {
            if (d.task != null) d.task.cancel();
            if (d.stato != Duello.Stato.FINE && d.scommessa > 0 && soldi != null) {
                soldi.deposita(d.pa, d.scommessa);
                soldi.deposita(d.pb, d.scommessa);
            }
            d.stato = Duello.Stato.FINE;
            if (d.manichino != null) try { d.manichino.remove(); } catch (Throwable ignored) { }
            for (Player p : new java.util.LinkedHashSet<>(d.tutti())) {
                if (p.isOnline()) { pulisciGiocatore(p); Location l = salvataggio.ripristina(p); tp(p, l != null ? l : spawnPrincipale()); }
            }
        }
        inDuello.clear();
        allenamenti.clear();
    }

    // ================== COMANDI ==================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Solo i giocatori possono usare /duel."); return true; }
        if (command.getName().equalsIgnoreCase("spec")) { spec(p, args.length > 0 ? args[0] : null); return true; }
        if (command.getName().equalsIgnoreCase("party")) { party(p, args); return true; }
        if (command.getName().equalsIgnoreCase("train")) { train(p, args); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("aiuto") || args[0].equalsIgnoreCase("help")) { aiuto(p); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "accetta", "accept" -> accetta(p, args.length > 1 ? args[1] : null);
            case "rifiuta", "deny" -> rifiuta(p, args.length > 1 ? args[1] : null);
            case "abbandona", "esci", "leave" -> abbandona(p);
            case "spec", "guarda" -> spec(p, args.length > 1 ? args[1] : null);
            case "top", "classifica" -> classifica(p);
            case "stats", "statistiche" -> mostraStats(p, args.length > 1 ? args[1] : null);
            case "2v2", "coda" -> coda(p);
            default -> sfida(p, args);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (command.getName().equalsIgnoreCase("party")) {
            if (args.length == 1) { for (String x : new String[]{"invite", "accept", "deny", "leave", "list"}) if (x.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(x); }
            else if (args.length == 2 && args[0].equalsIgnoreCase("invite")) for (Player o : Bukkit.getOnlinePlayers()) if (o != sender && o.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(o.getName());
            return out;
        }
        if (args.length == 1) {
            String s = args[0].toLowerCase(Locale.ROOT);
            for (String x : new String[]{"2v2", "accetta", "rifiuta", "abbandona", "top", "stats"}) if (x.startsWith(s)) out.add(x);
            for (Player o : Bukkit.getOnlinePlayers()) if (o.getName().toLowerCase(Locale.ROOT).startsWith(s) && o != sender) out.add(o.getName());
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("accetta") || args[0].equalsIgnoreCase("rifiuta")) && sender instanceof Player p) {
            Map<UUID, Richiesta> m = richieste.get(p.getUniqueId());
            if (m != null) for (UUID u : m.keySet()) { Player o = Bukkit.getPlayer(u); if (o != null) out.add(o.getName()); }
        } else if (args.length == 2) {
            out.addAll(Arrays.asList("100", "1k", "10k", "100k"));
        }
        return out;
    }

    private void classifica(Player p) {
        List<Statistiche.Riga> top = statistiche.top(10);
        p.sendMessage("§6§l⚔ TOP DUELLANTI ⚔");
        if (top.isEmpty()) { p.sendMessage("§7Ancora nessun duel finito."); return; }
        String[] colori = {"§6", "§f", "§c"};
        for (int i = 0; i < top.size(); i++) {
            Statistiche.Riga r = top.get(i);
            String c = i < 3 ? colori[i] : "§7";
            p.sendMessage(c + "#" + (i + 1) + " §e" + r.nome + " §7- §f" + r.elo + " ELO " + Statistiche.grado(r.elo) + " §7- §a" + r.vinte + " vinte §7/ §c" + r.perse + " perse §8(" + r.percentuale() + "%)");
        }
        Statistiche.Riga io = statistiche.di(p.getUniqueId(), p.getName());
        p.sendMessage("§7Tu: §f" + io.elo + " ELO " + Statistiche.grado(io.elo) + " §7- §a" + io.vinte + " vinte §7/ §c" + io.perse + " perse");
    }

    private void mostraStats(Player p, String nome) {
        Statistiche.Riga r;
        if (nome == null) r = statistiche.di(p.getUniqueId(), p.getName());
        else {
            Player o = Bukkit.getPlayerExact(nome);
            r = o != null ? statistiche.di(o.getUniqueId(), o.getName()) : statistiche.cerca(nome);
        }
        if (r == null) { p.sendMessage(P + "§cNessuna statistica per §f" + nome + "§c."); return; }
        p.sendMessage("§6§l⚔ Statistiche di " + r.nome + " ⚔");
        p.sendMessage("§7Vinte: §a" + r.vinte + "  §7Perse: §c" + r.perse + "  §7Giocate: §f" + r.giocate());
        p.sendMessage("§7Grado: " + Statistiche.grado(r.elo) + " §7(§f" + r.elo + " ELO§7)");
        p.sendMessage("§7Vittorie: §e" + r.percentuale() + "%");
        p.sendMessage("§7Serie attuale: §6" + r.serie + "  §7Serie migliore: §6" + r.migliore);
    }

    private void aiuto(Player p) {
        p.sendMessage("§6§l⚔ DUELLI ⚔");
        p.sendMessage("§e/duel <giocatore> [scommessa] §7- sfida qualcuno (es. §f/duel Mattix 10k§7)");
        p.sendMessage("§e/duel accetta [giocatore] §7- accetta una sfida");
        p.sendMessage("§e/train §7- allenati da solo con un manichino (§f/train leave §7per uscire)");
        p.sendMessage("§e/duel rifiuta [giocatore] §7- rifiuta una sfida");
        p.sendMessage("§e/duel abbandona §7- arrenditi (perdi la scommessa)");
        p.sendMessage("§e/spec <giocatore> §7- guarda il duel di qualcuno §8(§f/spec §8per uscire)");
        p.sendMessage("§e/duel 2v2 §7- mettiti in coda per un 2v2 §8(scrivilo di nuovo per uscire)");
        p.sendMessage("§e/duel top §7- i 10 migliori duellanti per ELO");
        p.sendMessage("§e/duel stats [giocatore] §7- vittorie, sconfitte e serie");
        p.sendMessage("§e/party invite <giocatore> §7- fai un party di 2, poi §f/duel <avversario> §7per un 2v2 o 2v1");
        p.sendMessage("§7Il tuo inventario viene salvato e ti viene ridato alla fine. Chi vince prende tutta la scommessa!");
    }

    private void sfida(Player p, String[] args) {
        if (mondo == null) { p.sendMessage(P + "§cIl mondo dei duel non è disponibile. Avvisa un admin."); return; }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) { p.sendMessage(P + "§cIl giocatore §f" + args[0] + " §cnon è online."); return; }
        if (t == p) { p.sendMessage(P + "§cNon puoi sfidare te stesso!"); return; }
        if (inDuello.containsKey(p.getUniqueId())) { p.sendMessage(P + "§cSei già in un duel."); return; }
        if (inDuello.containsKey(t.getUniqueId())) { p.sendMessage(P + "§f" + t.getName() + " §cè già in un duel."); return; }
        double bet = 0;
        if (args.length > 1) {
            bet = Soldi.leggi(args[1]);
            if (bet < 0) { p.sendMessage(P + "§cScommessa non valida. Esempi: §f500§c, §f10k§c, §f1.5m"); return; }
        }
        if (bet > 0 && (squadraDi(p).size() > 1 || squadraDi(t).size() > 1)) { p.sendMessage(P + "§cLe scommesse ci sono solo nei duel 1v1."); return; }
        if (bet > 0) {
            if (soldi == null || !soldi.attivo()) { p.sendMessage(P + "§cLe scommesse non sono disponibili (manca l'economia)."); return; }
            if (!soldi.ha(p, bet)) { p.sendMessage(P + "§cNon hai abbastanza soldi per scommettere §f" + Soldi.formato(bet) + "§c."); return; }
        }
        MenuKit h = new MenuKit(t.getUniqueId(), bet);
        Inventory inv = Bukkit.createInventory(h, 45, Component.text("Scegli il kit • " + t.getName(), NamedTextColor.DARK_GRAY));
        h.inv = inv;
        Kit[] kits = Kit.values();
        for (int i = 0; i < kits.length && i < MenuKit.SLOT.length; i++) inv.setItem(MenuKit.SLOT[i], kits[i].iconaMenu());
        p.openInventory(inv);
    }

    private void inviaSfida(Player p, UUID bersaglio, Kit kit, double bet) {
        Player t = Bukkit.getPlayer(bersaglio);
        if (t == null) { p.sendMessage(P + "§cQuel giocatore non è più online."); return; }
        Gruppo gp = gruppoDi.get(p.getUniqueId());
        if (gp != null && !gp.capo().equals(p.getUniqueId())) { p.sendMessage(P + "§cSolo il capo del party può lanciare la sfida."); return; }
        List<Player> ta = squadraDi(p), tb = squadraDi(t);
        if (ta.contains(t)) { p.sendMessage(P + "§cNon puoi sfidare il tuo compagno di party."); return; }
        for (Player q : ta) if (inDuello.containsKey(q.getUniqueId())) { p.sendMessage(P + "§f" + q.getName() + " §cè già in un duel."); return; }
        for (Player q : tb) if (inDuello.containsKey(q.getUniqueId())) { p.sendMessage(P + "§f" + q.getName() + " §cè già in un duel."); return; }
        if (bet > 0 && (ta.size() + tb.size()) > 2) { p.sendMessage(P + "§cLe scommesse ci sono solo nei duel 1v1."); return; }
        Richiesta r = new Richiesta(p.getUniqueId(), t.getUniqueId(), kit, bet);
        for (Player q : ta) r.teamDa.add(q.getUniqueId());
        for (Player q : tb) r.teamA.add(q.getUniqueId());
        for (UUID u : r.teamA) richieste.computeIfAbsent(u, k -> new HashMap<>()).put(p.getUniqueId(), r);

        String formato = ta.size() + "v" + tb.size();
        boolean squadre = ta.size() + tb.size() > 2;
        String nomiTa = nomiDi(ta), nomiTb = nomiDi(tb);
        String testoBet = bet > 0 ? " §7con scommessa §a" + Soldi.formato(bet) : "";
        p.sendMessage(P + "Sfida " + (squadre ? "§c" + formato + " §7" : "") + "inviata a §e" + nomiTb + " §7(§f" + kit.nome + "§7)" + testoBet + "§7. Scade tra 60 secondi.");
        for (Player q : ta) if (q != p) q.sendMessage(P + "§e" + p.getName() + " §7ha sfidato §e" + nomiTb + " §7(§f" + kit.nome + "§7) in un §c" + formato + "§7.");
        for (Player q : tb) {
            q.sendMessage("");
            q.sendMessage(P + "§e" + nomiTa + " §7" + (ta.size() > 1 ? "ti sfidano" : "ti sfida") + " a un duel §f" + kit.nome + (squadre ? " §c" + formato : "") + testoBet + "§7!");
            if (squadre) {
                String tuoi = tb.size() == 1 ? "§btu da solo" : "§btu e " + nomiDi(without(tb, q));
                q.sendMessage(P + "§cDuel " + formato + "§7: " + tuoi + " §7contro §e" + nomiTa);
            }
            Component riga = Component.text("   ")
                    .append(cliccabile("[ACCETTA]", NamedTextColor.GREEN, "/duel accetta " + p.getName()))
                    .append(Component.text("   "))
                    .append(cliccabile("[RIFIUTA]", NamedTextColor.RED, "/duel rifiuta " + p.getName()));
            q.sendMessage(riga);
            q.sendMessage("§7oppure scrivi §f/duel accetta " + p.getName());
            q.sendMessage("");
            suono(q, "minecraft:block.note_block.pling");
        }

        Bukkit.getScheduler().runTaskLater(this, () -> {
            boolean c = false;
            for (UUID u : r.teamA) {
                Map<UUID, Richiesta> m = richieste.get(u);
                if (m != null && m.get(r.da) == r) { m.remove(r.da); c = true; }
            }
            if (c) {
                Player da = Bukkit.getPlayer(r.da);
                if (da != null) da.sendMessage(P + "§7La tua sfida a §e" + nomiTb + " §7è scaduta.");
            }
        }, 20L * 60);
    }

    private static List<Player> without(List<Player> l, Player x) { List<Player> o = new ArrayList<>(l); o.remove(x); return o; }

    private static String nomiDi(List<Player> l) {
        StringBuilder sb = new StringBuilder();
        for (Player q : l) { if (sb.length() > 0) sb.append(" e "); sb.append(q.getName()); }
        return sb.toString();
    }

    /** la squadra con cui combatte p: il suo party (se c'è, e i compagni sono online) oppure solo lui */
    private List<Player> squadraDi(Player p) {
        List<Player> l = new ArrayList<>();
        Gruppo g = gruppoDi.get(p.getUniqueId());
        if (g != null) for (UUID u : g.membri) { Player q = Bukkit.getPlayer(u); if (q != null) l.add(q); }
        if (l.isEmpty()) l.add(p);
        return l;
    }

    private void rimuoviRichiesta(Richiesta r) {
        for (UUID u : r.teamA) { Map<UUID, Richiesta> m = richieste.get(u); if (m != null) m.remove(r.da); }
    }

    // ================== PARTY ==================

    private void party(Player p, String[] args) {
        UUID u = p.getUniqueId();
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "invite", "invita" -> {
                if (args.length < 2) { p.sendMessage(P + "§eUso: §f/party invite <giocatore>"); return; }
                Player t = Bukkit.getPlayerExact(args[1]);
                if (t == null) { p.sendMessage(P + "§cIl giocatore §f" + args[1] + " §cnon è online."); return; }
                if (t == p) { p.sendMessage(P + "§cNon puoi invitare te stesso."); return; }
                if (inDuello.containsKey(u) || inDuello.containsKey(t.getUniqueId())) { p.sendMessage(P + "§cUno di voi è in un duel."); return; }
                Gruppo g = gruppoDi.get(u);
                if (g != null && !g.capo().equals(u)) { p.sendMessage(P + "§cSolo il capo del party può invitare."); return; }
                if (g != null && g.membri.size() >= 2) { p.sendMessage(P + "§cIl party è già pieno (massimo 2 giocatori)."); return; }
                if (gruppoDi.containsKey(t.getUniqueId())) { p.sendMessage(P + "§f" + t.getName() + " §cè già in un party."); return; }
                invitiParty.put(t.getUniqueId(), u);
                p.sendMessage(P + "Invito al party inviato a §e" + t.getName() + "§7. Scade tra 60 secondi.");
                t.sendMessage("");
                t.sendMessage(P + "§e" + p.getName() + " §7ti invita nel suo party per i duel di squadra!");
                t.sendMessage(Component.text("   ")
                        .append(cliccabile("[ACCETTA]", NamedTextColor.GREEN, "/party accept " + p.getName()))
                        .append(Component.text("   "))
                        .append(cliccabile("[RIFIUTA]", NamedTextColor.RED, "/party deny")));
                t.sendMessage("");
                suono(t, "minecraft:block.note_block.pling");
                final UUID tu = t.getUniqueId();
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    if (u.equals(invitiParty.get(tu))) { invitiParty.remove(tu); Player a = Bukkit.getPlayer(u); if (a != null) a.sendMessage(P + "§7L'invito al party per §e" + t.getName() + " §7è scaduto."); }
                }, 20L * 60);
            }
            case "accept", "accetta" -> {
                UUID da = invitiParty.remove(u);
                if (da == null) { p.sendMessage(P + "§cNon hai inviti al party."); return; }
                Player capo = Bukkit.getPlayer(da);
                if (capo == null) { p.sendMessage(P + "§cChi ti ha invitato non è più online."); return; }
                if (gruppoDi.containsKey(u)) { p.sendMessage(P + "§cSei già in un party."); return; }
                Gruppo g = gruppoDi.get(da);
                if (g == null) { g = new Gruppo(da); gruppoDi.put(da, g); }
                if (g.membri.size() >= 2) { p.sendMessage(P + "§cIl party è già pieno."); return; }
                g.membri.add(u);
                gruppoDi.put(u, g);
                p.sendMessage(P + "Sei nel party di §e" + capo.getName() + "§7! Ora lui può sfidare con §f/duel <giocatore>§7.");
                capo.sendMessage(P + "§e" + p.getName() + " §7è entrato nel tuo party. Scrivi §f/duel <giocatore> §7per sfidare (2v2 o 2v1).");
            }
            case "deny", "rifiuta" -> {
                UUID da = invitiParty.remove(u);
                if (da == null) { p.sendMessage(P + "§cNon hai inviti al party."); return; }
                p.sendMessage(P + "Invito rifiutato.");
                Player capo = Bukkit.getPlayer(da);
                if (capo != null) capo.sendMessage(P + "§e" + p.getName() + " §cha rifiutato il party.");
            }
            case "leave", "esci" -> {
                if (!gruppoDi.containsKey(u)) { p.sendMessage(P + "§cNon sei in un party."); return; }
                if (inDuello.containsKey(u)) { p.sendMessage(P + "§cNon puoi lasciare il party durante un duel."); return; }
                scioglyParty(p, "ha lasciato il party");
            }
            default -> {
                Gruppo g = gruppoDi.get(u);
                if (g == null) {
                    p.sendMessage(P + "§7Non sei in un party. §f/party invite <giocatore> §7per farne uno (massimo 2).");
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (UUID m : g.membri) { Player q = Bukkit.getPlayer(m); if (sb.length() > 0) sb.append("§7, "); sb.append("§e").append(q != null ? q.getName() : "offline"); }
                p.sendMessage(P + "Il tuo party: " + sb + " §8(capo: " + (Bukkit.getPlayer(g.capo()) != null ? Bukkit.getPlayer(g.capo()).getName() : "offline") + ")");
            }
        }
    }

    /** chi esce scioglie il party di 2: l'altro resta solo */
    private void scioglyParty(Player p, String motivo) {
        Gruppo g = gruppoDi.remove(p.getUniqueId());
        if (g == null) return;
        for (UUID m : new ArrayList<>(g.membri)) {
            gruppoDi.remove(m);
            if (m.equals(p.getUniqueId())) continue;
            Player q = Bukkit.getPlayer(m);
            if (q != null) q.sendMessage(P + "§e" + p.getName() + " §7" + motivo + ": il party è sciolto.");
        }
        p.sendMessage(P + "Party sciolto.");
    }

    private Richiesta trovaRichiesta(Player p, String nome) {
        Map<UUID, Richiesta> m = richieste.get(p.getUniqueId());
        if (m == null || m.isEmpty()) { p.sendMessage(P + "§cNon hai sfide in attesa."); return null; }
        if (nome == null) {
            if (m.size() == 1) return m.values().iterator().next();
            p.sendMessage(P + "§cHai più sfide. Scrivi §f/duel accetta <nome>§c.");
            return null;
        }
        for (Richiesta r : m.values()) {
            Player da = Bukkit.getPlayer(r.da);
            if (da != null && da.getName().equalsIgnoreCase(nome)) return r;
        }
        p.sendMessage(P + "§cNessuna sfida da §f" + nome + "§c.");
        return null;
    }

    private void rifiuta(Player p, String nome) {
        Richiesta r = trovaRichiesta(p, nome);
        if (r == null) return;
        rimuoviRichiesta(r);
        p.sendMessage(P + "Sfida rifiutata.");
        for (UUID q : r.teamDa) { Player da = Bukkit.getPlayer(q); if (da != null) da.sendMessage(P + "§e" + p.getName() + " §cha rifiutato la sfida."); }
        for (UUID q : r.teamA) { Player c = Bukkit.getPlayer(q); if (c != null && c != p) c.sendMessage(P + "§e" + p.getName() + " §7ha rifiutato la sfida."); }
    }

    private void accetta(Player p, String nome) {
        Richiesta r = trovaRichiesta(p, nome);
        if (r == null) return;
        rimuoviRichiesta(r);
        List<Player> ta = new ArrayList<>(), tb = new ArrayList<>();
        for (UUID u : r.teamDa) { Player q = Bukkit.getPlayer(u); if (q == null) { p.sendMessage(P + "§cChi ti ha sfidato non è più online."); return; } ta.add(q); }
        for (UUID u : r.teamA) { Player q = Bukkit.getPlayer(u); if (q == null) { p.sendMessage(P + "§cUn giocatore della tua squadra non è più online."); return; } tb.add(q); }
        if (ta.isEmpty() || tb.isEmpty()) return;
        for (Player q : ta) if (inDuello.containsKey(q.getUniqueId())) { p.sendMessage(P + "§cUno di voi è già in un duel."); return; }
        for (Player q : tb) if (inDuello.containsKey(q.getUniqueId())) { p.sendMessage(P + "§cUno di voi è già in un duel."); return; }
        if (mondo == null) { p.sendMessage(P + "§cIl mondo dei duel non è disponibile."); return; }
        List<Player> tutti = new ArrayList<>(ta); tutti.addAll(tb);
        for (Player q : tutti) {
            String no = inAttesa.contains(q.getUniqueId()) ? "sta già per iniziare un duel" : motivo(q);
            if (no != null) { for (Player o : tutti) o.sendMessage(P + "§cDuel annullato: §f" + q.getName() + " " + no + "§c."); return; }
        }
        Player da = ta.get(0), b1 = tb.get(0);
        double scommessa = (ta.size() + tb.size() > 2) ? 0 : r.scommessa;
        if (scommessa > 0) {
            if (soldi == null || !soldi.attivo()) { p.sendMessage(P + "§cLe scommesse non sono disponibili."); return; }
            if (!soldi.ha(b1, scommessa)) { p.sendMessage(P + "§cNon hai abbastanza soldi: servono §f" + Soldi.formato(scommessa) + "§c."); da.sendMessage(P + "§e" + b1.getName() + " §cnon ha abbastanza soldi per la scommessa."); return; }
            if (!soldi.ha(da, scommessa)) { p.sendMessage(P + "§e" + da.getName() + " §cnon ha più abbastanza soldi."); da.sendMessage(P + "§cNon hai più abbastanza soldi per questa scommessa."); return; }
        }
        int slot = -1;
        for (int i = 0; i < MAX_SLOT; i++) if (!slotOccupati[i]) { slot = i; break; }
        if (slot < 0) { p.sendMessage(P + "§cTutte le arene sono occupate, riprova tra poco."); return; }
        avvia(slot, ta, tb, r.kit, scommessa);
    }

    private void abbandona(Player p) {
        if (allenamenti.containsKey(p.getUniqueId())) { esciAllenamento(p, true); return; }
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null) { p.sendMessage(P + "§cNon sei in un duel."); return; }
        if (d.stato == Duello.Stato.FINE) return;
        eliminato(d, p, p.getName() + " si è arreso", true);
    }

    // ================== CODA 2v2 ==================

    /** ogni voce e' uno da solo oppure un party di 2 */
    private final List<List<UUID>> coda = new ArrayList<>();
    private long ultimoAnnuncio;
    private static final Kit[] KIT_2V2 = {Kit.CLASSICO, Kit.SPADA, Kit.SOUP, Kit.NODEBUFF, Kit.GAPPLE, Kit.UHC, Kit.ARCO, Kit.ASCIA_SCUDO, Kit.MACE};

    private int inCoda() { int n = 0; for (List<UUID> g : coda) n += g.size(); return n; }
    private boolean esciCoda(UUID u) { return coda.removeIf(g -> g.contains(u)); }
    private void avvisaCoda(String m) { for (List<UUID> g : coda) for (UUID u : g) { Player q = Bukkit.getPlayer(u); if (q != null) q.sendMessage(m); } }

    private void coda(Player p) {
        if (esciCoda(p.getUniqueId())) { p.sendMessage(P + "Sei uscito dalla coda 2v2."); avvisaCoda(P + "§7Coda 2v2: §f" + inCoda() + "/4"); return; }
        if (mondo == null) { p.sendMessage(P + "§cIl mondo dei duel non è disponibile."); return; }
        if (inDuello.containsKey(p.getUniqueId()) || allenamenti.containsKey(p.getUniqueId())) { p.sendMessage(P + "§cSei già in un duel."); return; }
        Gruppo gr = gruppoDi.get(p.getUniqueId());
        if (gr != null && !gr.capo().equals(p.getUniqueId())) { p.sendMessage(P + "§cSolo il capo del party può entrare in coda."); return; }
        List<UUID> g = new ArrayList<>();
        for (Player q : squadraDi(p)) { esciCoda(q.getUniqueId()); g.add(q.getUniqueId()); }
        coda.add(g);
        avvisaCoda(P + "§7Coda 2v2: §f" + inCoda() + "/4§7. Intanto gioca normale, §f/duel 2v2 §7per uscire.");
        if (inCoda() < 4 && System.currentTimeMillis() - ultimoAnnuncio > 60_000) {
            ultimoAnnuncio = System.currentTimeMillis();
            for (Player o : Bukkit.getOnlinePlayers()) if (!g.contains(o.getUniqueId()))
                o.sendMessage(Component.text(P + "§e" + p.getName() + " §7cerca un §c2v2 §7(" + inCoda() + "/4) ").append(cliccabile("[ENTRA]", NamedTextColor.GREEN, "/duel 2v2")));
        }
        provaCoda();
    }

    private void provaCoda() {
        if (mondo == null || inCoda() < 4) return;
        List<List<UUID>> presi = new ArrayList<>();
        int n = 0;
        for (List<UUID> g : coda) {
            boolean ok = n + g.size() <= 4;
            for (UUID u : g) { Player q = Bukkit.getPlayer(u); if (q == null || motivo(q) != null || inAttesa.contains(u) || allenamenti.containsKey(u)) ok = false; }
            if (ok) { presi.add(g); n += g.size(); }
        }
        if (n != 4) return;
        int slot = -1;
        for (int i = 0; i < MAX_SLOT; i++) if (!slotOccupati[i]) { slot = i; break; }
        if (slot < 0) return;
        List<UUID> a = new ArrayList<>(), b = new ArrayList<>();
        presi.sort((x, y) -> y.size() - x.size());         // prima i party, che restano insieme
        if (presi.get(0).size() == 2) { a.addAll(presi.get(0)); for (int i = 1; i < presi.size(); i++) b.addAll(presi.get(i)); }
        else {                                             // quattro da soli: il piu forte col piu debole
            List<UUID> l = new ArrayList<>(); for (List<UUID> g : presi) l.addAll(g);
            l.sort((x, y) -> statistiche.di(y, null).elo - statistiche.di(x, null).elo);
            a.add(l.get(0)); a.add(l.get(3)); b.add(l.get(1)); b.add(l.get(2));
        }
        coda.removeAll(presi);
        List<Player> ta = new ArrayList<>(), tb = new ArrayList<>();
        for (UUID u : a) ta.add(Bukkit.getPlayer(u));
        for (UUID u : b) tb.add(Bukkit.getPlayer(u));
        Kit k = KIT_2V2[new Random().nextInt(KIT_2V2.length)];
        for (Player q : ta) q.sendMessage(P + "§a2v2 trovato! §e" + nomiDi(ta) + " §7contro §e" + nomiDi(tb) + " §7- kit §f" + k.nome);
        for (Player q : tb) q.sendMessage(P + "§a2v2 trovato! §e" + nomiDi(tb) + " §7contro §e" + nomiDi(ta) + " §7- kit §f" + k.nome);
        avvia(slot, ta, tb, k, 0);
    }

    /** vinte, perse, elo: li legge /stats */
    public int[] numeri(UUID u) {
        Statistiche.Riga r = statistiche.cerca(u);
        return r == null ? new int[]{0, 0, 1000} : new int[]{r.vinte, r.perse, r.elo};
    }

    // ================== DUEL ==================

    /** chi ha accettato e aspetta che l'arena sia pronta */
    private final Set<UUID> inAttesa = new HashSet<>();
    /** ultimo colpo dato o preso fuori dai duel: non si scappa da un combattimento con /duel, /train o /spec */
    private final Map<UUID, Long> colpi = new HashMap<>();
    private static final long COMBATTIMENTO = 15_000;

    private boolean inCombattimento(Player p) { return System.currentTimeMillis() - colpi.getOrDefault(p.getUniqueId(), 0L) < COMBATTIMENTO; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onColpoFuori(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v) || v.getWorld().getName().equals(MONDO)) return;
        Entity da = e.getDamager();
        Player k = da instanceof Player q ? q : da instanceof org.bukkit.entity.Projectile f && f.getShooter() instanceof Player q2 ? q2 : null;
        if (k == null || k.getUniqueId().equals(v.getUniqueId())) return;
        long ora = System.currentTimeMillis();
        colpi.put(v.getUniqueId(), ora); colpi.put(k.getUniqueId(), ora);
    }

    private static final Map<String, org.bukkit.block.data.BlockData> DATI = new HashMap<>();
    private static org.bukkit.block.data.BlockData dato(String b) {
        return DATI.computeIfAbsent(b, k -> {
            try { return Bukkit.createBlockData("minecraft:" + k); } catch (Throwable t) { }
            try { return Bukkit.createBlockData("minecraft:" + k.replaceAll("\\[.*", "")); } catch (Throwable t) { }
            return Bukkit.createBlockData("minecraft:stone");
        });
    }

    /** disegna l'arena fuori dal thread del gioco, poi la mette nel mondo un po' ogni tick: niente lag. Alla fine chiama poi. */
    private void costruisci(Duello d, Runnable poi) {
        segnaUsata(d.slot, true);
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            Arena ar = new Arena(d);
            try { ar.costruisci(); } catch (Throwable t) { getLogger().warning("Errore nella costruzione dell'arena: " + t); }
            if (!isEnabled()) return;
            Bukkit.getScheduler().runTask(this, () -> {
                d.pubblico = ar.pubblico;
                List<java.util.concurrent.CompletableFuture<?>> pezzi = new ArrayList<>();
                for (int x = (d.cx - ar.L) >> 4; x <= (d.cx + ar.L) >> 4; x++) for (int z = -ar.L >> 4; z <= ar.L >> 4; z++) pezzi.add(mondo.getChunkAtAsync(x, z, true));
                java.util.concurrent.CompletableFuture.allOf(pezzi.toArray(new java.util.concurrent.CompletableFuture[0])).whenComplete((v, err) -> {
                    if (isEnabled()) Bukkit.getScheduler().runTask(this, () -> { biglietti(d.cx, ar.L, true); posa(d, ar, poi); });
                });
            });
        });
    }

    /** tiene caricati i chunk dell'arena finche' serve */
    private void biglietti(int cx, int l, boolean metti) {
        for (int x = (cx - l) >> 4; x <= (cx + l) >> 4; x++) for (int z = -l >> 4; z <= l >> 4; z++)
            try { if (metti) mondo.addPluginChunkTicket(x, z, this); else mondo.removePluginChunkTicket(x, z, this); } catch (Throwable ignored) { }
    }

    private void posa(Duello d, Arena ar, Runnable poi) {
        final int[] i = {0};
        final org.bukkit.scheduler.BukkitTask[] t = new org.bukkit.scheduler.BukkitTask[1];
        t[0] = Bukkit.getScheduler().runTaskTimer(this, () -> {
            long fine = System.nanoTime() + 12_000_000L; // al massimo 12 ms per tick (un tick ne dura 50)
            while (i[0] < ar.lato * ar.lato && System.nanoTime() < fine) {
                int c = i[0]++, x = d.cx + c / ar.lato - ar.L, z = c % ar.lato - ar.L;
                for (int a = 0; a < Arena.ALTO; a++) {
                    String b = ar.blocchi[c * Arena.ALTO + a];
                    if (b != null) mondo.getBlockAt(x, d.y - Arena.SOTTO + a, z).setBlockData(dato(b), false);
                }
            }
            if (i[0] < ar.lato * ar.lato) return;
            t[0].cancel();
            poi.run();
        }, 1L, 1L);
    }

    // ---------- arene rimaste a meta (server spento durante un duel): si puliscono all'avvio ----------

    private final Set<Integer> usate = new java.util.TreeSet<>();
    private File fileUsate() { return new File(getDataFolder(), "arene-da-pulire.txt"); }

    private void segnaUsata(int slot, boolean si) {
        if (si ? !usate.add(slot) : !usate.remove(slot)) return;
        try {
            getDataFolder().mkdirs();
            StringBuilder b = new StringBuilder();
            for (int u : usate) b.append(u).append('\n');
            java.nio.file.Files.writeString(fileUsate().toPath(), b.toString());
        } catch (Exception e) { getLogger().warning("arene-da-pulire.txt: " + e); }
    }

    private void pulisciVecchie() {
        List<Integer> vecchie = new ArrayList<>();
        if (!fileUsate().exists()) for (int s = 0; s < 6; s++) vecchie.add(s); // la prima volta: le arene usate di piu
        else try { for (String r : java.nio.file.Files.readAllLines(fileUsate().toPath())) if (!r.isBlank()) vecchie.add(Integer.parseInt(r.trim())); }
        catch (Exception e) { getLogger().warning("arene-da-pulire.txt: " + e); }
        vecchie.removeIf(s -> s < 0 || s >= MAX_SLOT);
        for (int s : vecchie) { slotOccupati[s] = true; segnaUsata(s, true); }
        pulisciProssima(vecchie, 0);
    }

    private void pulisciProssima(List<Integer> l, int i) {
        if (i >= l.size()) return;
        svuota(l.get(i), 1000 * (l.get(i) + 1), 66, () -> pulisciProssima(l, i + 1));
    }

    /** il pubblico vero in prima fila: manichini vestiti da romani, fermi e invulnerabili */
    private void creaPubblico(Duello d) {
        int[] colori = {0xF0F0F0, 0xF0F0F0, 0xE8E0D0, 0xF0F0F0, 0xE8E0D0, 0xA01818, 0xE0B020, 0xB0B0B0, 0xD06A18, 0x6A1890, 0x5AA0D0};
        EntityType tipo;
        try { tipo = EntityType.valueOf("MANNEQUIN"); } catch (Throwable t) { return; }
        spawnManichino = true;
        try {
            for (double[] q : d.pubblico) {
                Entity m = mondo.spawnEntity(new Location(mondo, d.cx + q[0] + 0.5, q[1] + 0.0, q[2] + 0.5, (float) q[3], 12f), tipo);
                try { m.setPersistent(false); m.setSilent(true); m.setInvulnerable(true); m.setGravity(false); } catch (Throwable ignored) { }
                if (!(m instanceof org.bukkit.entity.LivingEntity le)) continue;
                try { le.setAI(false); le.setCollidable(false); } catch (Throwable ignored) { }
                try {
                    int c = colori[(int) q[4] % colori.length];
                    le.getEquipment().setChestplate(Kit.pelle("leather_chestplate", c));
                    le.getEquipment().setLeggings(Kit.pelle("leather_leggings", c));
                } catch (Throwable ignored) { }
            }
        } catch (Throwable t) { getLogger().warning("Pubblico non creato: " + t); }
        finally { spawnManichino = false; }
    }

    private void avvia(int slot, List<Player> ta, List<Player> tb, Kit kit, double bet) {
        slotOccupati[slot] = true;
        Duello d = new Duello(slot, ta, tb, kit, bet, mondo);
        for (Player p : d.tutti()) { inAttesa.add(p.getUniqueId()); p.sendMessage(P + "§aSfida accettata! §7Preparo l'arena..."); }
        costruisci(d, () -> inizia(d));
    }

    /** perche' un giocatore non puo cominciare adesso (null = puo) */
    private String motivo(Player p) {
        if (Bukkit.getPlayer(p.getUniqueId()) != p) return "è uscito";
        if (p.isDead()) return "è morto";
        if (inDuello.containsKey(p.getUniqueId())) return "è già in un duel";
        if (inCombattimento(p)) return "è in combattimento";
        return null;
    }

    private void inizia(Duello d) {
        List<Player> tutti = d.tutti(), ta = d.teamA, tb = d.teamB;
        final Kit kit = d.kit; final double bet = d.scommessa;
        for (Player p : tutti) inAttesa.remove(p.getUniqueId());
        String no = null;
        for (Player p : tutti) { String m = motivo(p); if (m != null && no == null) no = p.getName() + " " + m; }
        if (no == null && bet > 0) {
            if (!soldi.preleva(d.pa, bet)) no = d.pa.getName() + " non ha più i soldi";
            else if (!soldi.preleva(d.pb, bet)) { soldi.deposita(d.pa, bet); no = d.pb.getName() + " non ha più i soldi"; }
        }
        if (no != null) {
            for (Player q : tutti) if (q.isOnline()) q.sendMessage(P + "§cDuel annullato: §f" + no + "§c.");
            pulisciArena(d);
            return;
        }
        for (Player p : tutti) {
            if (spettatori.containsKey(p.getUniqueId())) esciSpec(p, false);
            p.closeInventory(); // prima di salvare: quello che ha nel banco, sul mouse o in /sell torna suo
        }
        List<Player> salvati = new ArrayList<>();
        for (Player p : tutti) {
            if (!salvataggio.salva(p)) {
                // non rischiamo di perdere l'inventario: annulla
                for (Player q : tutti) q.sendMessage(P + "§cErrore nel salvataggio dell'inventario, duel annullato.");
                if (bet > 0) { soldi.deposita(d.pa, bet); soldi.deposita(d.pb, bet); }
                for (Player q : salvati) if (salvataggio.esiste(q.getUniqueId())) salvataggio.ripristina(q);
                pulisciArena(d);
                return;
            }
            salvati.add(p);
        }
        for (Player p : tutti) inDuello.put(p.getUniqueId(), d);
        boolean arrivati = true;
        for (Player p : tutti) if (arrivati) arrivati = preparaGiocatore(d, p, d.isA(p.getUniqueId()));
        if (!arrivati) { // qualcosa blocca il teletrasporto: niente kit nel mondo normale
            d.stato = Duello.Stato.FINE;
            if (bet > 0) { soldi.deposita(d.pa, bet); soldi.deposita(d.pb, bet); }
            for (Player p : tutti) { inDuello.remove(p.getUniqueId()); ripristinaQuandoVivo(p, 0); p.sendMessage(P + "§cTeletrasporto bloccato, duel annullato."); }
            pulisciArena(d);
            return;
        }
        creaPubblico(d);

        String testoBet = bet > 0 ? " §7- in palio §a" + Soldi.formato(bet * 2) : "";
        String formato = ta.size() + "v" + tb.size();
        for (Player p : tutti) {
            String contro = d.nomi(!d.isA(p.getUniqueId()));
            p.sendMessage(P + "Duel §f" + kit.nome + (d.eSquadre() ? " §c" + formato : "") + " §7contro §e" + contro + testoBet);
            if (d.eSquadre()) p.sendMessage(P + "§7Vince la squadra che elimina tutti gli avversari. §eAttento: i compagni si possono colpire con esplosioni e frecce!");
            if (kit.combo()) p.sendMessage(P + "§eVince chi fa per primo §f100 colpi§e! Vita infinita.");
            if (kit.bedwars()) p.sendMessage(P + "§eRompi il letto nemico! Finché hai il letto, rinasci. Altezza massima dei ponti: §f25 blocchi §esopra lo spawn.");
            if (kit == Kit.UHC) p.sendMessage(P + "§eNiente rigenerazione naturale: solo mele d'oro!");
            if (kit.soup()) p.sendMessage(P + "§eClick destro con la zuppa in mano: §f+3,5 cuori §esubito! Niente rigenerazione naturale.");
            if (kit.sumo()) p.sendMessage(P + "§eSpingi l'avversario giù dalla piattaforma! Chi cade perde.");
            if (kit.rush()) p.sendMessage(P + "§eFai il ponte ed entra nel §fportale §edell'avversario! La lana sparisce dopo 3 secondi. Se cadi rinasci subito.");
            if (kit.bridge()) p.sendMessage(P + "§eAttraversa il ponte 1x20 ed entra nel §fportale §edell'avversario! Chi segna §f3 punti §evince. Hai §f2 stack di blocchi §ee §f3 mele d'oro §eche ti curano tutto. Arco: 1 tiro ogni 3 secondi.");
            if (kit.combo18()) p.sendMessage(P + "§eCombo 1.8: niente ricarica dei colpi! Finché hai l'armatura prendi pochissimo danno: rompila all'avversario e uccidilo.");
            if (kit == Kit.ASCIA_SCUDO) p.sendMessage(P + "§eL'ascia rompe lo scudo: usala per aprire la difesa dell'avversario!");
            if (kit.orbital()) p.sendMessage(P + "§eMira l'avversario e usa la canna: §f8 TNT §esubito! Inventario pieno di totem, ricarica 1s: vince chi uccide.");
            if (!kit.sumo() && !kit.combo() && !kit.combo18() && kit != Kit.ASCIA_SCUDO && kit != Kit.CRYSTAL && kit != Kit.ORBITAL) p.sendMessage(P + "§7Con la spada in mano: §fclick destro §7= difesa (blocchi i colpi).");
        }

        d.conto = 3;
        d.task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (d.stato == Duello.Stato.FINE) return;
            if (d.stato == Duello.Stato.PREPARAZIONE) {
                if (d.conto > 0) {
                    String sotto = d.kit.bridge() ? "§c" + d.puntiA + " §8- §9" + d.puntiB : "§7Preparati...";
                    for (Player p : d.tutti()) { titolo(p, "§e" + d.conto, sotto); suono(p, "minecraft:block.note_block.hat"); }
                    d.conto--;
                } else {
                    d.stato = Duello.Stato.COMBATTIMENTO;
                    for (Player p : d.tutti()) { sblocca(p); titolo(p, "§c§lVIA!", "§7" + d.kit.nome); suono(p, "minecraft:entity.ender_dragon.growl"); }
                }
                return;
            }
            d.secondi++;
            if (d.kit.combo()) {
                Component barra = Component.text("Colpi: ", NamedTextColor.GRAY)
                        .append(Component.text(d.nomi(true) + " " + d.colpiA, NamedTextColor.RED))
                        .append(Component.text("  vs  ", NamedTextColor.DARK_GRAY))
                        .append(Component.text(d.nomi(false) + " " + d.colpiB, NamedTextColor.AQUA));
                for (Player q : d.tutti()) q.sendActionBar(barra);
            }
            int resta = d.kit.durataSecondi - d.secondi;
            if (resta == 60 || resta == 10) { for (Player q : d.tutti()) q.sendMessage(P + "§eMancano " + resta + " secondi! Poi è pareggio."); }
            if (resta <= 0) finisci(d, null, "tempo scaduto");
        }, 20L, 20L);
    }

    /** falso se il teletrasporto non riesce (in quel caso niente kit) */
    private boolean preparaGiocatore(Duello d, Player p, boolean squadraA) {
        p.closeInventory();
        for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(e.getType());
        p.getInventory().clear();
        p.setGameMode(GameMode.SURVIVAL);
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setLevel(0); p.setExp(0f);
        guarisci(p);
        if (!tp(p, d.spawnPer(p))) return false;
        d.kit.dai(p, squadraA);
        if (d.kit == Kit.CRYSTAL) velocizzaAttacco(p);
        blocca(p);
        try {
            WorldBorder wb = Bukkit.createWorldBorder();
            wb.setCenter(d.cx + 0.5, 0.5);
            wb.setSize(d.raggioBordo() * 2 + 1);
            wb.setWarningDistance(0);
            wb.setDamageAmount(0);
            wb.setDamageBuffer(0);
            p.setWorldBorder(wb);
        } catch (Throwable ignored) { }
        if (d.kit.combo()) p.setMaximumNoDamageTicks(10);
        if (d.kit.combo18()) { velocizzaAttacco(p); p.setMaximumNoDamageTicks(2); }
        return true;
    }

    // ---------- blocco nel conto alla rovescia (velocità e salto a zero, niente messaggi) ----------

    private static Object attributo(String nome) {
        try {
            Class<?> reg = Class.forName("org.bukkit.Registry");
            Object attr = reg.getField("ATTRIBUTE").get(null);
            Object a = reg.getMethod("get", org.bukkit.NamespacedKey.class).invoke(attr, org.bukkit.NamespacedKey.minecraft(nome));
            if (a != null) return a;
        } catch (Throwable ignored) { }
        return null;
    }

    private static Object istanza(Player p, String nome) {
        Object a = attributo(nome);
        if (a == null) return null;
        try {
            for (Method m : p.getClass().getMethods())
                if (m.getName().equals("getAttribute") && m.getParameterCount() == 1) return m.invoke(p, a);
        } catch (Throwable ignored) { }
        return null;
    }

    private static double leggiBase(Object ist, double def) {
        if (ist == null) return def;
        try { return (double) ist.getClass().getMethod("getBaseValue").invoke(ist); } catch (Throwable t) { return def; }
    }

    private static void scriviBase(Object ist, double v) {
        if (ist == null) return;
        try { ist.getClass().getMethod("setBaseValue", double.class).invoke(ist, v); } catch (Throwable ignored) { }
    }

    private void blocca(Player p) {
        if (bloccati.containsKey(p.getUniqueId())) return;
        Object vel = istanza(p, "movement_speed"), salto = istanza(p, "jump_strength");
        bloccati.put(p.getUniqueId(), new double[]{leggiBase(vel, 0.1), leggiBase(salto, 0.42)});
        scriviBase(vel, 0);
        scriviBase(salto, 0);
    }

    private void sblocca(Player p) {
        double[] v = bloccati.remove(p.getUniqueId());
        if (v == null) return;
        scriviBase(istanza(p, "movement_speed"), v[0] > 0 ? v[0] : 0.1);
        scriviBase(istanza(p, "jump_strength"), v[1] > 0 ? v[1] : 0.42);
    }

    private void guarisci(Player p) {
        try { p.setHealth(20.0); } catch (Throwable ignored) { }
        p.setFoodLevel(20);
        p.setSaturation(10f);
        p.setFireTicks(0);
        p.setFallDistance(0);
        try { p.setAbsorptionAmount(0); } catch (Throwable ignored) { }
    }

    // ---------- FAST CRYSTAL: niente attesa tra un colpo e l'altro ----------

    private void velocizzaAttacco(Player p) {
        Object ist = istanza(p, "attack_speed");
        if (ist == null) return;
        scriviBase(ist, 100.0);
        attaccoVeloce.add(p.getUniqueId());
    }

    private void normalizzaAttacco(Player p) {
        if (!attaccoVeloce.remove(p.getUniqueId())) return;
        scriviBase(istanza(p, "attack_speed"), 4.0);
    }

    // ---------- DIFESA: click destro con la spada ----------

    private static boolean eSpada(ItemStack i) {
        return i != null && !i.getType().isAir() && i.getType().name().endsWith("_sword");
    }

    /** Chi ha una spada in mano e la mano sinistra libera riceve uno scudo: il click destro blocca i colpi. */
    private void aggiornaDifesa() {
        Material scudo = Material.matchMaterial("shield");
        if (scudo == null) return;
        for (Duello d : new HashSet<>(inDuello.values())) {
            // niente scudo dove la mano sinistra serve per i totem (Crystal, Orbital) o dove non si combatte con la spada (Sumo, Combo)
            boolean attivo = d.stato == Duello.Stato.COMBATTIMENTO && !d.kit.sumo() && !d.kit.combo() && !d.kit.combo18() && d.kit != Kit.ASCIA_SCUDO && d.kit != Kit.CRYSTAL && d.kit != Kit.ORBITAL;
            for (Player p : d.tutti()) {
                if (!p.isOnline()) continue;
                UUID u = p.getUniqueId();
                boolean spada = attivo && !d.morti.contains(u) && !inRinascita.contains(u) && !p.isDead()
                        && eSpada(p.getInventory().getItemInMainHand());
                ItemStack off = p.getInventory().getItemInOffHand();
                boolean haScudo = off != null && off.getType() == scudo;
                boolean vuota = off == null || off.getType().isAir();
                if (spada) {
                    if (!haScudo && vuota) { p.getInventory().setItemInOffHand(ItemStack.of(scudo, 1)); conScudo.add(u); }
                } else if (haScudo && conScudo.remove(u)) {
                    p.getInventory().setItemInOffHand(null);
                }
            }
        }
        for (UUID u : new HashSet<>(conScudo)) {
            if (inDuello.containsKey(u)) continue;
            conScudo.remove(u);
            Player p = Bukkit.getPlayer(u);
            if (p == null) continue;
            ItemStack off = p.getInventory().getItemInOffHand();
            if (off != null && off.getType() == scudo) p.getInventory().setItemInOffHand(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onScambioMano(org.bukkit.event.player.PlayerSwapHandItemsEvent e) {
        if (conScudo.contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onButta(org.bukkit.event.player.PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (conScudo.contains(p.getUniqueId()) && inDuello.containsKey(p.getUniqueId())) {
            // niente cose buttate dentro al duel: tolgo solo lo scudo se è quello in mano sinistra
            ItemStack off = p.getInventory().getItemInOffHand();
            if (off != null && off.getType() == Material.matchMaterial("shield")) e.setCancelled(true);
        }
    }

    /** Toglie al giocatore le cose del duel (bordo, ecc). */
    private void pulisciGiocatore(Player p) {
        sblocca(p);
        normalizzaAttacco(p);
        conScudo.remove(p.getUniqueId());
        try { p.setWorldBorder(null); } catch (Throwable ignored) { }
        try { p.setMaximumNoDamageTicks(20); } catch (Throwable ignored) { }
        rinascitaBedwars.remove(p.getUniqueId());
        inRinascita.remove(p.getUniqueId());
    }

    private void morte(Duello d, Player morto) {
        if (d.stato != Duello.Stato.COMBATTIMENTO) return;
        boolean isA = d.isA(morto.getUniqueId());
        Player altro = d.giocatore(d.avversario(morto.getUniqueId()));
        if (d.kit.bedwars() && (isA ? d.lettoA : d.lettoB)) {
            // ha ancora il letto: rinasce subito alla sua base
            for (PotionEffect e : new ArrayList<>(morto.getActivePotionEffects())) morto.removePotionEffect(e.getType());
            guarisci(morto);
            tp(morto, d.spawnPer(morto));
            d.kit.dai(morto, isA);
            titolo(morto, "§cSEI MORTO!", "§7Il tuo letto c'è ancora: rinasci");
            altro.sendMessage(P + "§aHai ucciso §e" + morto.getName() + "§a! Ma ha ancora il letto.");
            return;
        }
        finisci(d, altro.getUniqueId(), morto.getName() + " è morto");
    }

    /**
     * Toglie un giocatore dal duel. Se la sua squadra ha ancora qualcuno vivo, lui resta a guardare;
     * altrimenti la squadra avversaria vince.
     */
    private void eliminato(Duello d, Player p, String motivo, boolean guarda) {
        if (d.stato == Duello.Stato.FINE) return;
        UUID u = p.getUniqueId();
        boolean sa = d.isA(u);
        d.morti.add(u);
        if (!d.squadraViva(sa)) { finisci(d, d.avversario(u), motivo); return; }
        for (Player q : d.tutti()) q.sendMessage(P + "§c☠ §e" + p.getName() + " §7è fuori dal duel §8(" + motivo + ")");
        inRinascita.remove(u);
        rinascitaBedwars.remove(u);
        rinascitaBridge.remove(u);
        if (guarda && p.isOnline() && !p.isDead()) {
            p.getInventory().clear();
            p.setGameMode(GameMode.SPECTATOR);
            Location vista = d.centro().add(0, 10, 0);
            vista.setPitch(50f);
            tp(p, vista);
        }
    }

    /** vincitore = null significa pareggio. Il vincitore è un giocatore della squadra che vince. */
    private void finisci(Duello d, UUID vincitore, String motivo) {
        if (d.stato == Duello.Stato.FINE) return;
        d.stato = Duello.Stato.FINE;
        if (d.task != null) { d.task.cancel(); d.task = null; }

        if (vincitore == null) {
            if (d.scommessa > 0 && soldi != null) { soldi.deposita(d.pa, d.scommessa); soldi.deposita(d.pb, d.scommessa); }
            for (Player p : d.tutti()) {
                titolo(p, "§e§lPAREGGIO", "§7" + motivo);
                p.sendMessage(P + "§ePareggio (" + motivo + ")." + (d.scommessa > 0 ? " Ti sono stati ridati §a" + Soldi.formato(d.scommessa) + "§e." : ""));
            }
        } else {
            boolean winA = d.isA(vincitore);
            List<Player> vinc = d.squadra(winA), perd = d.squadra(!winA);
            boolean squadre = d.eSquadre();
            double premio = squadre ? 0 : d.scommessa * 2;
            Player w = vinc.get(0), l = perd.get(0);
            if (premio > 0 && soldi != null) soldi.deposita(w, premio);
            for (Player q : vinc) {
                titolo(q, "§a§lVITTORIA!", premio > 0 ? "§7Hai vinto §a" + Soldi.formato(premio) : "§7" + motivo);
                suono(q, "minecraft:ui.toast.challenge_complete");
            }
            for (Player q : perd) perso(q);
            if (!squadre) {
                statistiche.vittoria(w.getUniqueId(), w.getName(), l.getUniqueId(), l.getName());
                Statistiche.Riga sw = statistiche.di(w.getUniqueId(), null);
                if (sw.serie >= 3) w.sendMessage(P + "§6🔥 Serie di §f" + sw.serie + " §6vittorie di fila!");
            }
            List<UUID> iv = new ArrayList<>(), ip = new ArrayList<>();
            for (Player q : vinc) { iv.add(q.getUniqueId()); statistiche.di(q.getUniqueId(), q.getName()); }
            for (Player q : perd) { ip.add(q.getUniqueId()); statistiche.di(q.getUniqueId(), q.getName()); }
            int punti = statistiche.elo(iv, ip);
            for (Player q : d.tutti()) {
                int e = statistiche.di(q.getUniqueId(), null).elo;
                q.sendMessage(P + "ELO: " + (d.isA(q.getUniqueId()) == winA ? "§a+" : "§c-") + punti + " §7(§f" + e + "§7) " + Statistiche.grado(e));
            }
            String chi = d.nomi(winA), contro = d.nomi(!winA);
            String msg = P + "§e" + chi + (vinc.size() > 1 ? " §7hanno battuto §e" : " §7ha battuto §e") + contro + " §7in un duel §f" + d.kit.nome
                    + (squadre ? " §c" + d.teamA.size() + "v" + d.teamB.size() : "")
                    + (premio > 0 ? " §7e vince §a" + Soldi.formato(premio) : "") + "§7!";
            for (Player o : Bukkit.getOnlinePlayers()) o.sendMessage(msg);
        }

        Bukkit.getScheduler().runTaskLater(this, () -> {
            for (Player p : d.tutti()) {
                if (inDuello.get(p.getUniqueId()) == d) inDuello.remove(p.getUniqueId());
                if (Bukkit.getPlayer(p.getUniqueId()) == p) ripristinaQuandoVivo(p, 0); // se e' uscito e rientrato ci pensa onEntra
            }
            for (Map.Entry<UUID, Spettatore> e : new ArrayList<>(spettatori.entrySet())) {
                if (e.getValue().duello != d) continue;
                Player s = Bukkit.getPlayer(e.getKey());
                if (s != null) { esciSpec(s, false); s.sendMessage(P + "Il duel è finito."); }
                else spettatori.remove(e.getKey());
            }
            pulisciArena(d);
        }, 60L);
    }

    /** Ridà inventario e posizione. Se il giocatore è morto (schermata di morte) aspetta che rinasca. */
    private void ripristinaQuandoVivo(Player p, int tentativi) {
        // solo il giocatore di adesso: quello di prima di un riavvio della connessione non conta piu, e gli si perderebbe tutto
        if (Bukkit.getPlayer(p.getUniqueId()) != p || tentativi > 600) return;
        if (p.isDead() || inDuello.containsKey(p.getUniqueId())) {
            Bukkit.getScheduler().runTaskLater(this, () -> ripristinaQuandoVivo(p, tentativi + 1), 10L);
            return;
        }
        pulisciGiocatore(p);
        Location l = salvataggio.ripristina(p);
        if (l == null) {
            if (p.getWorld().getName().equals(MONDO)) l = spawnPrincipale();
            else return;
        }
        if (l.getWorld() == null) l = spawnPrincipale();
        tpSicuro(p, l, 0);
    }

    private void tpSicuro(Player p, Location l, int tentativi) {
        tp(p, l);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline() || inDuello.containsKey(p.getUniqueId())) return;
            if (p.getWorld().getName().equals(MONDO)) {
                if (tentativi < 20) tpSicuro(p, l, tentativi + 1);
                else tp(p, spawnPrincipale());
            }
        }, 20L);
    }

    private boolean tp(Player p, Location l) {
        tpPermesso.add(p.getUniqueId());
        try { return p.teleport(l); } finally { tpPermesso.remove(p.getUniqueId()); }
    }

    private Location spawnPrincipale() {
        return Bukkit.getWorlds().get(0).getSpawnLocation();
    }

    // ================== ARENA ==================

    /** Svuota l'arena un pezzo alla volta (senza lag), poi libera lo slot. */
    private void pulisciArena(Duello d) { svuota(d.slot, d.cx, d.kit.raggio + Arena.extra(d.kit) + 4, null); }

    private void togliEntita(int cx, int r) {
        try {
            for (Entity e : mondo.getNearbyEntities(new Location(mondo, cx + 0.5, 101, 0.5), r + 4, 130, r + 4)) if (!(e instanceof Player)) e.remove();
        } catch (Throwable ignored) { }
    }

    private void svuota(int slot, int cx, int r, Runnable poi) {
        slotOccupati[slot] = true;
        List<java.util.concurrent.CompletableFuture<?>> pezzi = new ArrayList<>();
        for (int x = (cx - r) >> 4; x <= (cx + r) >> 4; x++) for (int z = -r >> 4; z <= r >> 4; z++) pezzi.add(mondo.getChunkAtAsync(x, z, true));
        java.util.concurrent.CompletableFuture.allOf(pezzi.toArray(new java.util.concurrent.CompletableFuture[0])).whenComplete((v, err) -> {
            if (isEnabled()) Bukkit.getScheduler().runTask(this, () -> { biglietti(cx, r, true); svuotaOra(slot, cx, r, poi); });
        });
    }

    private void svuotaOra(int slot, int cx, int r, Runnable poi) {
        togliEntita(cx, r);
        final int lato = 2 * r + 1;
        final int[] i = {0};
        final org.bukkit.scheduler.BukkitTask[] t = new org.bukkit.scheduler.BukkitTask[1];
        t[0] = Bukkit.getScheduler().runTaskTimer(this, () -> {
            long fine = System.nanoTime() + 6_000_000L;
            while (i[0] < lato * lato && System.nanoTime() < fine) {
                int c = i[0]++;
                for (int y = 100 - Arena.SOTTO; y <= 100 + Arena.SOPRA; y++) {
                    Block b = mondo.getBlockAt(cx - r + c / lato, y, c % lato - r);
                    if (!b.getType().isAir()) b.setType(Material.AIR, false);
                }
            }
            if (i[0] < lato * lato) return;
            t[0].cancel();
            togliEntita(cx, r);
            biglietti(cx, r, false);
            segnaUsata(slot, false);
            slotOccupati[slot] = false;
            if (poi != null) poi.run();
        }, 1L, 1L);
    }

    // ================== SCONFITTA ==================

    /** chi perde: suono forte di campana e scritta grande */
    private void perso(Player q) {
        // resta 4 secondi (gli altri titoli 3,5) cosi' si legge bene
        try {
            q.showTitle(Title.title(Component.text("HAI PERSO", NamedTextColor.RED), Component.text("SEI STATO MOGGATO", NamedTextColor.GRAY),
                    Title.Times.times(java.time.Duration.ofMillis(300), java.time.Duration.ofSeconds(4), java.time.Duration.ofSeconds(1))));
        } catch (Throwable t) { titolo(q, "§c§lHAI PERSO", "§f§lSEI STATO MOGGATO"); }
        for (int k = 0; k < 3; k++) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                try { q.playSound(q.getLocation(), "minecraft:block.bell.use", 4f, 0.8f); } catch (Throwable ignored) { }
            }, k * 5L);
        }
    }

    // ================== COMBO 1.8 ==================

    private void consumaArmatura(Player p, int quanto) {
        if (!p.isOnline()) return;
        ItemStack[] arm = p.getInventory().getArmorContents();
        boolean rotto = false;
        for (int i = 0; i < arm.length; i++) {
            ItemStack a = arm[i];
            if (a == null || a.getType().isAir()) continue;
            org.bukkit.inventory.meta.ItemMeta m = a.getItemMeta();
            if (!(m instanceof org.bukkit.inventory.meta.Damageable dm)) continue;
            int max = a.getType().getMaxDurability();
            if (max <= 0) continue;
            int nuovo = dm.getDamage() + quanto;
            if (nuovo >= max) { arm[i] = null; rotto = true; continue; }
            dm.setDamage(nuovo);
            a.setItemMeta(m);
        }
        p.getInventory().setArmorContents(arm);
        if (rotto) suono(p, "minecraft:entity.item.break");
    }

    @EventHandler(ignoreCancelled = true)
    public void onArco(org.bukkit.event.entity.EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null || !d.kit.bridge()) return;
        // The Bridge: arco infinito, un tiro ogni 3 secondi
        Material arco = Material.matchMaterial("bow");
        Bukkit.getScheduler().runTask(this, () -> { try { p.setCooldown(arco, 60); } catch (Throwable ignored) { } });
    }

    /** The Bridge: la mela d'oro cura tutta la vita */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMelaBridge(org.bukkit.event.player.PlayerItemConsumeEvent e) {
        Player p = e.getPlayer();
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null || !d.kit.bridge() || e.getItem().getType() != Material.matchMaterial("golden_apple")) return;
        Bukkit.getScheduler().runTask(this, () -> {
            if (p.isOnline() && !p.isDead() && inDuello.get(p.getUniqueId()) == d) try { p.setHealth(20.0); } catch (Throwable ignored) { }
        });
    }

    // ================== /train: ALLENAMENTO CON MANICHINO ==================

    private final Map<UUID, Duello> allenamenti = new HashMap<>();
    private boolean spawnManichino;
    static final Kit[] KIT_TRAIN = {Kit.CRYSTAL, Kit.MACE, Kit.MACE_SPEAR, Kit.MACE_ELYTRA, Kit.SPADA, Kit.CLASSICO, Kit.NODEBUFF,
        Kit.GAPPLE, Kit.COMBO18, Kit.ASCIA_SCUDO, Kit.UHC, Kit.ARCO, Kit.COBWEB, Kit.SOUP};

    static class MenuTrain implements InventoryHolder {
        Inventory inv;
        public Inventory getInventory() { return inv; }
    }

    private void train(Player p, String[] args) {
        if (args.length > 0 && (args[0].equalsIgnoreCase("leave") || args[0].equalsIgnoreCase("esci"))) {
            if (!allenamenti.containsKey(p.getUniqueId())) { p.sendMessage(P + "§cNon ti stai allenando."); return; }
            esciAllenamento(p, true);
            return;
        }
        if (allenamenti.containsKey(p.getUniqueId())) { p.sendMessage(P + "§7Ti stai già allenando. Scrivi §f/train leave §7per uscire."); return; }
        if (inDuello.containsKey(p.getUniqueId()) || spettatori.containsKey(p.getUniqueId())) { p.sendMessage(P + "§cFinisci prima il duel."); return; }
        if (inCombattimento(p)) { p.sendMessage(P + "§cSei in combattimento."); return; }
        MenuTrain h = new MenuTrain();
        Inventory inv = Bukkit.createInventory(h, 36, Component.text("Allenamento", NamedTextColor.DARK_GREEN));
        h.inv = inv;
        for (int i = 0; i < KIT_TRAIN.length && i < MenuKit.SLOT.length; i++) inv.setItem(MenuKit.SLOT[i], KIT_TRAIN[i].iconaMenu());
        p.openInventory(inv);
    }

    @EventHandler
    public void onClickTrain(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuTrain)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int raw = e.getRawSlot();
        for (int i = 0; i < KIT_TRAIN.length && i < MenuKit.SLOT.length; i++) {
            if (MenuKit.SLOT[i] == raw) {
                Kit k = KIT_TRAIN[i];
                Bukkit.getScheduler().runTask(this, () -> { p.closeInventory(); iniziaAllenamento(p, k); });
                return;
            }
        }
    }

    @EventHandler
    public void onTrascinaTrain(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof MenuTrain) e.setCancelled(true);
    }

    private final Map<UUID, Long> ultimoTrain = new HashMap<>();

    private void iniziaAllenamento(Player p, Kit kit) {
        UUID u = p.getUniqueId();
        if (inDuello.containsKey(u) || allenamenti.containsKey(u) || spettatori.containsKey(u) || mondo == null) return;
        if (inAttesa.contains(u)) { p.sendMessage(P + "§cAspetta, sto già preparando un'arena."); return; }
        if (inCombattimento(p)) { p.sendMessage(P + "§cSei in combattimento."); return; }
        long resta = 10_000 - (System.currentTimeMillis() - ultimoTrain.getOrDefault(u, 0L));
        if (resta > 0) { p.sendMessage(P + "§cAspetta " + (resta / 1000 + 1) + "s."); return; }
        int slot = -1;
        for (int i = 0; i < MAX_SLOT; i++) if (!slotOccupati[i]) { slot = i; break; }
        if (slot < 0) { p.sendMessage(P + "§cTutte le arene sono occupate, riprova tra poco."); return; }
        ultimoTrain.put(u, System.currentTimeMillis());
        slotOccupati[slot] = true;
        inAttesa.add(u);
        Duello d = new Duello(slot, List.of(p), List.of(p), kit, 0, mondo);
        d.allenamento = true;
        p.sendMessage(P + "§7Preparo l'arena...");
        costruisci(d, () -> allena(d, p, kit));
    }

    private void allena(Duello d, Player p, Kit kit) {
        inAttesa.remove(p.getUniqueId());
        String no = motivo(p);
        if (no == null && spettatori.containsKey(p.getUniqueId())) no = "sta guardando un duel";
        if (no != null) { if (p.isOnline()) p.sendMessage(P + "§cAllenamento annullato."); pulisciArena(d); return; }
        p.closeInventory();
        if (!salvataggio.salva(p)) {
            p.sendMessage(P + "§cErrore nel salvataggio dell'inventario, allenamento annullato.");
            pulisciArena(d);
            return;
        }
        inDuello.put(p.getUniqueId(), d);
        allenamenti.put(p.getUniqueId(), d);
        if (!preparaGiocatore(d, p, true)) { p.sendMessage(P + "§cTeletrasporto bloccato."); esciAllenamento(p, true); return; }
        creaPubblico(d);
        sblocca(p);
        d.stato = Duello.Stato.COMBATTIMENTO;
        creaManichino(d);
        titolo(p, "§a§lALLENAMENTO", "§7" + kit.nome);
        p.sendMessage(P + "§aAllenamento §f" + kit.nome + "§a: il manichino non muore mai e ti dice quanto danno fai.");
        p.sendMessage(P + "§7Se muori torni all'inizio con il kit nuovo. Per uscire: §f/train leave");
        d.task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            Entity m = d.manichino;
            if (m == null || !m.isValid()) { creaManichino(d); return; }
            if (m.getLocation().getY() < d.y - 30 || !d.dentroBordo(m.getLocation())) {
                tp2(m, d.spawnB);
            }
        }, 40L, 40L);
    }

    private void tp2(Entity e, Location l) { try { e.teleport(l); } catch (Throwable ignored) { } }

    private void creaManichino(Duello d) {
        Location l = d.spawnB.clone();
        Entity m = null;
        spawnManichino = true;
        try {
            EntityType tipo;
            try { tipo = EntityType.valueOf("MANNEQUIN"); } catch (Throwable t) { tipo = EntityType.valueOf("ZOMBIE"); }
            m = mondo.spawnEntity(l, tipo);
        } catch (Throwable t) {
            getLogger().warning("Manichino non creato: " + t);
        } finally { spawnManichino = false; }
        if (m == null) return;
        try { m.customName(Component.text("Manichino", NamedTextColor.YELLOW)); m.setCustomNameVisible(true); } catch (Throwable ignored) { }
        try { m.setPersistent(false); m.setSilent(true); } catch (Throwable ignored) { }
        if (m instanceof org.bukkit.entity.LivingEntity le) {
            try { le.setAI(false); } catch (Throwable ignored) { }
            try { le.setRemoveWhenFarAway(false); } catch (Throwable ignored) { }
            try {
                org.bukkit.inventory.EntityEquipment eq = le.getEquipment();
                if (eq != null) {
                    eq.setHelmet(Kit.it("netherite_helmet", 1, "protection:4"));
                    eq.setChestplate(Kit.it("netherite_chestplate", 1, "protection:4"));
                    eq.setLeggings(Kit.it("netherite_leggings", 1, "protection:4"));
                    eq.setBoots(Kit.it("netherite_boots", 1, "protection:4"));
                }
            } catch (Throwable ignored) { }
        }
        d.manichino = m;
    }

    private Duello allenamentoDelManichino(Entity e) {
        for (Duello d : allenamenti.values()) if (d.manichino != null && d.manichino.equals(e)) return d;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDannoManichino(EntityDamageEvent e) {
        Duello d = allenamentoDelManichino(e.getEntity());
        if (d == null) return;
        if (!(e.getEntity() instanceof org.bukkit.entity.LivingEntity le)) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID) { e.setCancelled(true); tp2(le, d.spawnB); return; }
        e.setCancelled(false);
        double danno = e.getFinalDamage();
        if (danno >= le.getHealth()) e.setDamage(0); // non muore mai
        double max = 20;
        try { max = le.getMaxHealth(); } catch (Throwable ignored) { }
        final double mx = max;
        Bukkit.getScheduler().runTask(this, () -> { try { if (!le.isDead()) le.setHealth(mx); } catch (Throwable ignored) { } });
        Player chi = d.pa;
        if (chi != null && chi.isOnline())
            chi.sendActionBar(Component.text("Danno: ", NamedTextColor.GRAY).append(Component.text(String.format(Locale.ROOT, "%.1f❤", danno / 2.0), NamedTextColor.RED)));
    }

    private void rinasciAllenamento(Player p, Duello d) {
        if (!p.isOnline() || inDuello.get(p.getUniqueId()) != d) return;
        for (PotionEffect ef : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(ef.getType());
        guarisci(p);
        tp(p, d.spawnA);
        d.kit.dai(p, true);
        titolo(p, "§e↺", "§7Ricominci");
    }

    private void esciAllenamento(Player p, boolean ridai) {
        Duello d = allenamenti.remove(p.getUniqueId());
        if (d == null) return;
        d.stato = Duello.Stato.FINE;
        if (d.task != null) { d.task.cancel(); d.task = null; }
        if (d.manichino != null) try { d.manichino.remove(); } catch (Throwable ignored) { }
        inDuello.remove(p.getUniqueId());
        if (ridai && p.isOnline()) {
            ripristinaQuandoVivo(p, 0);
            p.sendMessage(P + "§7Allenamento finito.");
        } else {
            pulisciGiocatore(p);
        }
        pulisciArena(d);
    }

    // ================== EVENTI ==================

    @EventHandler(priority = EventPriority.LOW)
    public void onClickScudo(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!conScudo.contains(p.getUniqueId())) return;
        if (e.getSlot() == 40 || e.getRawSlot() == 45) e.setCancelled(true);
    }

    @EventHandler
    public void onClickMenu(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuKit h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int raw = e.getRawSlot();
        Kit[] kits = Kit.values();
        for (int i = 0; i < kits.length && i < MenuKit.SLOT.length; i++) {
            if (MenuKit.SLOT[i] == raw) {
                Kit k = kits[i];
                Bukkit.getScheduler().runTask(this, () -> { p.closeInventory(); inviaSfida(p, h.bersaglio, k, h.scommessa); });
                return;
            }
        }
    }

    @EventHandler
    public void onTrascinaMenu(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof MenuKit) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDanno(EntityDamageEvent e) {
        // chi è in duel non può colpire chi non è il suo avversario
        if (e instanceof EntityDamageByEntityEvent ev && ev.getDamager() instanceof Player att) {
            Duello da = inDuello.get(att.getUniqueId());
            if (da != null && e.getEntity() instanceof Player vp && !da.nemici(att.getUniqueId(), vp.getUniqueId())) {
                e.setCancelled(true); return;
            }
        }
        if (!(e.getEntity() instanceof Player p)) return;
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null) {
            if (e instanceof EntityDamageByEntityEvent ev && ev.getDamager() instanceof Player att && inDuello.containsKey(att.getUniqueId())) e.setCancelled(true);
            return;
        }
        if (d.stato != Duello.Stato.COMBATTIMENTO) { e.setCancelled(true); return; }
        if (e instanceof EntityDamageByEntityEvent ev && ev.getDamager() instanceof Player att
                && !d.nemici(att.getUniqueId(), p.getUniqueId())) { e.setCancelled(true); return; }

        EntityDamageEvent.DamageCause causa = e.getCause();
        if (inRinascita.contains(p.getUniqueId())) { e.setCancelled(true); return; }
        if (d.allenamento) {
            // in allenamento non si muore: torni all'inizio con il kit nuovo
            if (e.getFinalDamage() >= p.getHealth() && !haTotem(p)) {
                e.setCancelled(true);
                Bukkit.getScheduler().runTask(this, () -> rinasciAllenamento(p, d));
            }
            return;
        }
        if (d.kit.combo18() && e instanceof EntityDamageByEntityEvent ev2 && ev2.getDamager() instanceof Player) {
            // finché ha l'armatura completa prende pochissimo danno, ma l'armatura si consuma in fretta
            int pezzi = 0;
            for (ItemStack a : p.getInventory().getArmorContents()) if (a != null && !a.getType().isAir()) pezzi++;
            if (pezzi == 4) e.setDamage(e.getDamage() * 0.15);
            Bukkit.getScheduler().runTask(this, () -> consumaArmatura(p, 3));
        }
        if (d.kit.sumo() || d.kit.rush()) {
            // a sumo non si perde vita: i colpi servono solo a spingere
            if (e instanceof EntityDamageByEntityEvent) e.setDamage(0);
            else e.setCancelled(true);
            return;
        }
        if (d.kit.combo()) {
            if (causa == EntityDamageEvent.DamageCause.VOID) { e.setCancelled(true); return; }
            if (!(e instanceof EntityDamageByEntityEvent)) { e.setCancelled(true); return; }
            if (e.getFinalDamage() >= p.getHealth()) e.setDamage(0);
            Bukkit.getScheduler().runTask(this, () -> { try { if (!p.isDead()) p.setHealth(20.0); } catch (Throwable ignored) { } });
            return;
        }
        // colpo mortale: il giocatore muore davvero (schermata di morte). Il resto lo fa onMorteVera.
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onColpoCombo(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v) || !(e.getDamager() instanceof Player att)) return;
        Duello d = inDuello.get(v.getUniqueId());
        if (d == null || !d.kit.combo() || d.stato != Duello.Stato.COMBATTIMENTO) return;
        if (!d.nemici(att.getUniqueId(), v.getUniqueId())) return;
        int colpi;
        if (d.isA(att.getUniqueId())) colpi = ++d.colpiA; else colpi = ++d.colpiB;
        if (colpi >= 100) finisci(d, att.getUniqueId(), att.getName() + " ha fatto 100 colpi");
    }

    private boolean haTotem(Player p) {
        Material t = Material.matchMaterial("totem_of_undying");
        ItemStack a = p.getInventory().getItemInMainHand(), b = p.getInventory().getItemInOffHand();
        return (a != null && a.getType() == t) || (b != null && b.getType() == t);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRigenera(EntityRegainHealthEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null || !d.kit.senzaRigenerazione()) return;
        EntityRegainHealthEvent.RegainReason r = e.getRegainReason();
        if (r == EntityRegainHealthEvent.RegainReason.SATIATED || r == EntityRegainHealthEvent.RegainReason.REGEN) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFame(FoodLevelChangeEvent e) {
        HumanEntity h = e.getEntity();
        Duello d = inDuello.get(h.getUniqueId());
        if (d != null && (d.kit.combo() || d.kit.sumo() || d.kit.soup() || d.kit.rush() || d.stato != Duello.Stato.COMBATTIMENTO)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMorteVera(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (!p.getWorld().getName().equals(MONDO) && !inDuello.containsKey(p.getUniqueId())) return;
        // nel mondo dei duel non cade mai niente: l'inventario vero è salvato su file
        e.setKeepInventory(false);
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.setKeepLevel(false);
        try { e.deathMessage(null); } catch (Throwable ignored) { }
        // niente schermata "Rinasci": se il gamerule non esiste lo faccio rinascere io
        Bukkit.getScheduler().runTaskLater(this, () -> rinasciSubito(p), 2L);
        Duello d = inDuello.get(p.getUniqueId());
        if (d != null && d.allenamento) return; // rinasce all'inizio (onRinascita)
        if (d != null && d.stato == Duello.Stato.COMBATTIMENTO) {
            boolean isA = d.isA(p.getUniqueId());
            Player killer = p.getKiller();
            Player altro = (killer != null && d.nemici(killer.getUniqueId(), p.getUniqueId())) ? killer : d.giocatore(d.avversario(p.getUniqueId()));
            String come = d.kit.sumo() ? " è caduto giù dalla piattaforma" : " è stato ucciso da " + altro.getName();
            String vita = d.kit.sumo() ? "" : " §8(§c" + cuori(altro) + "❤ §7rimasti§8)";
            for (Player o : d.tutti()) o.sendMessage(P + "§c☠ §e" + p.getName() + "§7" + come + vita);
            for (UUID u : spettatori.keySet()) if (spettatori.get(u).duello == d) { Player s = Bukkit.getPlayer(u); if (s != null) s.sendMessage(P + "§c☠ §e" + p.getName() + "§7" + come + vita); }
            if (d.kit.bridge()) {
                rinascitaBridge.add(p.getUniqueId());
            } else if (d.kit.bedwars() && (isA ? d.lettoA : d.lettoB)) {
                rinascitaBedwars.add(p.getUniqueId());
                altro.sendMessage(P + "§a" + p.getName() + " ha ancora il letto: rinasce tra 3 secondi.");
            } else eliminato(d, p, p.getName() + come, true);
        }
    }

    private static String cuori(Player p) {
        try { return String.format(Locale.ROOT, "%.1f", p.getHealth() / 2.0); } catch (Throwable t) { return "?"; }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRinascita(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Duello d = inDuello.get(p.getUniqueId());
        if (d != null && d.morti.contains(p.getUniqueId()) && d.stato != Duello.Stato.FINE) {
            // eliminato in un duel di squadra: guarda dall'alto finché il duel non finisce
            Location vista = d.centro().add(0, 10, 0);
            vista.setPitch(50f);
            e.setRespawnLocation(vista);
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (p.isOnline() && d.morti.contains(p.getUniqueId()) && d.stato != Duello.Stato.FINE) { p.getInventory().clear(); p.setGameMode(GameMode.SPECTATOR); }
            }, 1L);
            return;
        }
        if (d != null && rinascitaBridge.remove(p.getUniqueId()) && d.stato != Duello.Stato.FINE) {
            boolean isA = d.isA(p.getUniqueId());
            e.setRespawnLocation(d.spawnPer(p));
            // rinasci subito e puoi colpire e essere colpito da subito: nessuna protezione
            Bukkit.getScheduler().runTaskLater(this, () -> { guarisci(p); d.kit.dai(p, isA); try { p.setNoDamageTicks(0); } catch (Throwable ignored) { } }, 1L);
            return;
        }
        if (d != null && rinascitaBedwars.remove(p.getUniqueId()) && d.stato == Duello.Stato.COMBATTIMENTO) {
            Location vista = d.centro().add(0, 10, 0);
            vista.setPitch(50f);
            e.setRespawnLocation(vista);
            Bukkit.getScheduler().runTaskLater(this, () -> rinasciDopo(d, p), 1L);
            return;
        }
        if (d != null && d.stato == Duello.Stato.FINE && salvataggio.esiste(p.getUniqueId())) {
            // duel finito: rinasce direttamente dove era prima del duel
            Location l = salvataggio.posizione(p.getUniqueId());
            e.setRespawnLocation(l != null && l.getWorld() != null ? l : spawnPrincipale());
            return;
        }
        if (d != null && d.allenamento) {
            e.setRespawnLocation(d.spawnA);
            Bukkit.getScheduler().runTaskLater(this, () -> { if (p.isOnline() && inDuello.get(p.getUniqueId()) == d) { guarisci(p); d.kit.dai(p, true); } }, 1L);
            return;
        }
        if (d != null) { e.setRespawnLocation(d.spawnPer(p)); return; }
        if (salvataggio.esiste(p.getUniqueId())) {
            Location l = salvataggio.posizione(p.getUniqueId());
            if (l != null && l.getWorld() != null) e.setRespawnLocation(l);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntra(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        sblocca(p);
        // sicurezza: se era rimasto bloccato (server spento durante il conto alla rovescia) lo sblocco
        Object vel = istanza(p, "movement_speed"), salto = istanza(p, "jump_strength");
        if (vel != null && leggiBase(vel, 0.1) <= 0) scriviBase(vel, 0.1);
        if (salto != null && leggiBase(salto, 0.42) <= 0) scriviBase(salto, 0.42);
        Object att = istanza(p, "attack_speed");
        if (att != null && leggiBase(att, 4.0) > 20) scriviBase(att, 4.0); // era in Crystal/Combo quando il server si è spento
        if (p.getWorld().getName().equals(MONDO) && p.getGameMode() == GameMode.SPECTATOR && !p.hasPermission("duelli.admin"))
            p.setGameMode(GameMode.SURVIVAL); // era spettatore quando il server si è spento
        if (salvataggio.esiste(p.getUniqueId())) {
            // è uscito durante un duel: subito via dall'arena e subito le sue cose, senza un attimo col kit addosso
            if (!p.isDead()) { ripristinaQuandoVivo(p, 0); return; }
            p.getInventory().clear();
            Bukkit.getScheduler().runTaskLater(this, () -> ripristinaQuandoVivo(p, 0), 20L);
        } else if (p.getWorld().getName().equals(MONDO)) {
            Bukkit.getScheduler().runTaskLater(this, () -> { if (p.isOnline() && !inDuello.containsKey(p.getUniqueId())) tpSicuro(p, spawnPrincipale(), 0); }, 20L);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEsce(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID u = p.getUniqueId();
        if (spettatori.containsKey(u)) esciSpec(p, false);
        colpi.remove(u);
        sblocca(p);
        normalizzaAttacco(p);
        conScudo.remove(u);
        esciCoda(u);
        invitiParty.remove(u);
        invitiParty.values().removeIf(x -> x.equals(u));
        if (gruppoDi.containsKey(u) && !inDuello.containsKey(u)) scioglyParty(p, "è uscito dal server");
        richieste.remove(u);
        for (Map<UUID, Richiesta> m : richieste.values()) m.remove(u);
        if (allenamenti.containsKey(u)) { esciAllenamento(p, false); return; }
        Duello d = inDuello.get(u);
        if (d != null) {
            if (d.stato != Duello.Stato.FINE) eliminato(d, p, p.getName() + " è uscito dal server", false);
            inDuello.remove(u);
            // l'inventario vero resta salvato su file e gli verrà ridato quando rientra
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMuove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        Location da = e.getFrom(), a = e.getTo();
        if (a == null) return;
        Spettatore sp = spettatori.get(p.getUniqueId());
        if (sp != null) {
            // lo spettatore resta dentro l'arena che sta guardando
            Duello d = sp.duello;
            if (!d.dentroBordo(a) || a.getY() < d.y - 25 || a.getY() > d.y + 45) {
                if (d.dentroBordo(da) && da.getY() >= d.y - 25 && da.getY() <= d.y + 45) e.setTo(da);
                else Bukkit.getScheduler().runTask(this, () -> tp(p, d.centro().add(0, 6, 0)));
            }
            return;
        }
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null) return;
        if (d.morti.contains(p.getUniqueId())) { if (!d.dentroBordo(a)) e.setTo(da); return; }
        if (d.stato == Duello.Stato.PREPARAZIONE) {
            // di solito non si muove (velocità a zero); se si muove lo stesso lo rimetto fermo, senza messaggi
            if (da.getX() != a.getX() || da.getZ() != a.getZ()) {
                Location fermo = da.clone(); fermo.setYaw(a.getYaw()); fermo.setPitch(a.getPitch());
                e.setTo(fermo);
            }
            return;
        }
        if (inRinascita.contains(p.getUniqueId())) {
            if (!d.dentroBordo(a)) e.setTo(da);
            return;
        }
        if (d.allenamento) {
            double lim = d.kit == Kit.CRYSTAL ? d.y - 58 : d.y - 30;
            if (a.getY() < lim) { e.setTo(d.spawnA); p.setFallDistance(0); Bukkit.getScheduler().runTask(this, () -> rinasciAllenamento(p, d)); return; }
            if (!d.dentroBordo(a)) { if (d.dentroBordo(da)) e.setTo(da); else e.setTo(d.spawnA); }
            return;
        }
        if (d.kit.portali() && d.stato == Duello.Stato.COMBATTIMENTO) {
            int porta = portaBridge(d, a);
            if (porta != 0) {
                boolean mia = (porta == 1) == d.isA(p.getUniqueId());
                if (mia) { e.setTo(d.spawnPer(p)); return; }
                if (d.kit.rush()) { finisci(d, p.getUniqueId(), p.getName() + " ha segnato nel portale!"); return; }
                punto(d, p);
                return;
            }
            if (d.kit.bridge() && a.getY() < d.y - 12) {
                if (!p.isDead()) { p.setFallDistance(0); try { p.setHealth(0.0); } catch (Throwable ignored) { } }
                return;
            }
            if (a.getY() < d.y - 12) {
                Player altro = d.giocatore(d.avversario(p.getUniqueId()));
                for (Player o : d.tutti()) o.sendMessage(P + "§e" + p.getName() + " §7è caduto" + (altro != null ? " §8(§7spinto da §e" + altro.getName() + "§8)" : ""));
                // Battle Rush: rinasci subito alla tua base, senza attese né protezioni
                for (PotionEffect ef : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(ef.getType());
                guarisci(p);
                p.setFallDistance(0);
                e.setTo(d.spawnPer(p));
                Bukkit.getScheduler().runTask(this, () -> { d.kit.dai(p, d.isA(p.getUniqueId())); try { p.setNoDamageTicks(0); } catch (Throwable ignored) { } });
                return;
            }
        }
        double limite = d.kit.sumo() ? d.y - 1.5 : (d.kit == Kit.CRYSTAL ? d.y - 58 : d.y - 30);
        if (a.getY() < limite) {
            if (d.stato == Duello.Stato.COMBATTIMENTO && !d.kit.combo()) {
                // caduto nel vuoto (o giù dalla piattaforma a sumo): muore davvero
                if (!p.isDead()) { p.setFallDistance(0); try { p.setHealth(0.0); } catch (Throwable ignored) { } }
                return;
            }
            e.setTo(d.stato == Duello.Stato.COMBATTIMENTO ? d.spawnPer(p) : d.centro());
            p.setFallDistance(0);
            return;
        }
        if (!d.dentroBordo(a)) {
            if (d.dentroBordo(da)) e.setTo(da);
            else Bukkit.getScheduler().runTask(this, () -> tp(p, d.spawnPer(p)));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeletrasporto(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        if (tpPermesso.contains(p.getUniqueId())) return;
        Location a = e.getTo();
        boolean dentroMondo = a != null && a.getWorld() != null && a.getWorld().getName().equals(MONDO);
        boolean daComando = e.getCause() == PlayerTeleportEvent.TeleportCause.COMMAND;
        Spettatore sp = spettatori.get(p.getUniqueId());
        if (sp != null) {
            if (!dentroMondo || !sp.duello.dentroBordo(a)) {
                e.setCancelled(true);
                if (daComando) p.sendMessage(P + "§cStai guardando un duel. Scrivi §f/spec §cper uscire.");
            }
            return;
        }
        Duello d = inDuello.get(p.getUniqueId());
        if (d != null) {
            // dentro l'arena va bene (perle, chorus, e i "rimetti fermo" del movimento): niente messaggi
            if (dentroMondo && d.dentroBordo(a)) return;
            e.setCancelled(true);
            if (daComando) p.sendMessage(P + "§cNon puoi teletrasportarti durante un duel. Usa §f/duel abbandona§c.");
            return;
        }
        if (dentroMondo && !p.hasPermission("duelli.admin")) {
            e.setCancelled(true);
            p.sendMessage(P + "§cQuesto è il mondo dei duel. Usa §f/duel <giocatore>§c o §f/spec <giocatore>§c.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onComando(PlayerCommandPreprocessEvent e) {
        boolean spett = spettatori.containsKey(e.getPlayer().getUniqueId());
        if (!inDuello.containsKey(e.getPlayer().getUniqueId()) && !spett) return;
        String cmd = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if (cmd.contains(":")) cmd = cmd.substring(cmd.indexOf(':') + 1);
        if (!COMANDI_OK.contains(cmd)) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(spett ? P + "§cMentre guardi un duel puoi usare solo §f/spec §c(per uscire) e §f/msg§c."
                    : P + "§cDurante il duel puoi usare solo §f/duel abbandona §ce §f/msg§c.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiazza(BlockPlaceEvent e) {
        Block b = e.getBlock();
        if (!b.getWorld().getName().equals(MONDO)) return;
        Player p = e.getPlayer();
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null) { if (!p.hasPermission("duelli.admin")) e.setCancelled(true); return; }
        if (d.stato != Duello.Stato.COMBATTIMENTO || b.getY() > d.y + 55) { e.setCancelled(true); return; }
        if (d.kit.orbital()) { e.setCancelled(true); return; } // niente blocchi
        if (d.kit.bridge()) {
            if (b.getY() > d.y + 6) { e.setCancelled(true); p.sendMessage(P + "§cNon puoi costruire più in alto di così."); return; }
            for (boolean lato : new boolean[] {true, false}) { // niente blocchi addosso a chi rinasce
                Location s = d.spawn(lato);
                if (Math.abs(b.getX() - s.getBlockX()) <= 1 && Math.abs(b.getZ() - s.getBlockZ()) <= 1 && b.getY() >= s.getBlockY() && b.getY() <= s.getBlockY() + 2) { e.setCancelled(true); return; }
            }
        }
        if (d.kit.bedwars() && b.getY() > d.spawn(true).getBlockY() + 25) {
            e.setCancelled(true);
            p.sendMessage(P + "§cAltezza massima: §f25 blocchi §csopra lo spawn.");
            return;
        }
        if (d.kit.portali() && Math.abs(b.getX() - d.cx) <= 2 && b.getY() >= d.y - 2 && b.getY() <= d.y + 4
                && (Math.abs(b.getZ() - (-Arena.BRIDGE_Z - 2)) <= 2 || Math.abs(b.getZ() - (Arena.BRIDGE_Z + 2)) <= 2)) {
            e.setCancelled(true); return; // non si può chiudere il portale
        }
        d.piazzati.add(Duello.chiave(b));
        if (d.kit.rush()) {
            Material tipo = b.getType();
            String k = Duello.chiave(b);
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (b.getType() == tipo && d.piazzati.remove(k)) b.setType(Material.AIR, false);
            }, 60L);
        }
    }

    // ================== ORBITAL FIGHT ==================

    private final Map<UUID, Long> ultimoOrbital = new HashMap<>();

    @EventHandler(priority = EventPriority.HIGH)
    public void onOrbital(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null || !d.kit.orbital()) return;
        ItemStack i = e.getItem();
        if (i == null || i.getType() != Material.matchMaterial("fishing_rod")) return;
        e.setCancelled(true);
        if (d.stato != Duello.Stato.COMBATTIMENTO) return;
        long ora = System.currentTimeMillis();
        Long ult = ultimoOrbital.get(p.getUniqueId());
        if (ult != null && ora - ult < 1000) {
            p.sendMessage(P + "§cRicarica: §f1s");
            return;
        }
        Location punto = null;
        Player o = d.giocatore(d.avversario(p.getUniqueId()));
        Location occhi = p.getEyeLocation();
        Vector dir = occhi.getDirection();
        if (o != null && o.isOnline() && o.getWorld().equals(p.getWorld())) {
            Vector v = o.getLocation().add(0, 1, 0).toVector().subtract(occhi.toVector());
            double t = v.dot(dir);
            if (t > 0 && t < 60 && v.clone().subtract(dir.clone().multiply(t)).length() < 1.3) punto = o.getLocation();
        }
        if (punto == null) {
            Block b = p.getTargetBlockExact(60);
            if (b != null) punto = b.getLocation().add(0.5, 1, 0.5);
        }
        if (punto == null) { p.sendMessage(P + "§cMira l'avversario o un blocco."); return; }
        ultimoOrbital.put(p.getUniqueId(), ora);
        World w = punto.getWorld();
        w.playSound(punto, "minecraft:entity.tnt.primed", 3f, 0.8f);
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * 2 * k / 8;
            Location l = punto.clone().add(Math.cos(a) * 1.2, 0.2, Math.sin(a) * 1.2);
            Entity ent = w.spawnEntity(l, EntityType.TNT);
            if (ent instanceof TNTPrimed tnt) { tnt.setFuseTicks(8); tnt.setVelocity(new Vector(0, 0, 0)); }
        }
    }

    /** dopo ogni totem usato, il prossimo va in mano da solo */
    @EventHandler
    public void onTotemUsato(EntityResurrectEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null || !d.kit.orbital()) return;
        Bukkit.getScheduler().runTaskLater(this, () -> {
            Material t = Material.matchMaterial("totem_of_undying");
            PlayerInventory inv = p.getInventory();
            ItemStack off = inv.getItemInOffHand();
            if (off == null || off.getType() != t) {
                for (int s = 0; s < 36; s++) {
                    ItemStack x = inv.getItem(s);
                    if (x != null && x.getType() == t) { inv.setItem(s, null); inv.setItemInOffHand(x); break; }
                }
            }
            int resto = 0;
            for (int s = 0; s < 36; s++) { ItemStack x = inv.getItem(s); if (x != null && x.getType() == t) resto++; }
            ItemStack o2 = inv.getItemInOffHand();
            if (o2 != null && o2.getType() == t) resto++;
            for (Player q : d.tutti()) q.sendMessage(P + "§e" + p.getName() + " §7ha perso un totem §8(§f" + resto + " §7rimasti§8)");
        }, 1L);
    }

    @EventHandler
    public void onEsplosioneBlocchi(org.bukkit.event.block.BlockExplodeEvent e) {
        if (e.getBlock().getWorld() == null || !e.getBlock().getWorld().getName().equals(MONDO)) return;
        // le ancore scavano il pavimento, ma non toccano muri, tribune e il fondo di bedrock
        Duello d = null;
        for (Duello x : new HashSet<>(inDuello.values())) if (Math.abs(e.getBlock().getX() - x.cx) < 500) { d = x; break; }
        final Duello dd = d;
        e.blockList().removeIf(b -> {
            if (b.getType() == Material.matchMaterial("bedrock")) return true;
            return dd == null || Math.abs(b.getX() - dd.cx) > dd.kit.raggio || Math.abs(b.getZ()) > dd.kit.raggio;
        });
    }

    @EventHandler
    public void onEsplosione(EntityExplodeEvent e) {
        if (e.getLocation().getWorld() != null && e.getLocation().getWorld().getName().equals(MONDO)) e.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onRompi(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!b.getWorld().getName().equals(MONDO)) return;
        Player p = e.getPlayer();
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null) { if (!p.hasPermission("duelli.admin")) e.setCancelled(true); return; }
        if (d.stato != Duello.Stato.COMBATTIMENTO) { e.setCancelled(true); return; }
        int letto = d.lettoDi(b);
        if (letto != 0) {
            boolean mio = (letto == 1) == d.isA(p.getUniqueId());
            if (mio) { e.setCancelled(true); p.sendMessage(P + "§cNon puoi rompere il tuo letto!"); return; }
            e.setDropItems(false);
            if (letto == 1) d.lettoA = false; else d.lettoB = false;
            for (Player q : d.squadra(letto == 1)) {
                titolo(q, "§c§lLETTO DISTRUTTO!", "§7Se muori, hai perso");
                suono(q, "minecraft:entity.wither.death");
            }
            p.sendMessage(P + "§aHai distrutto il letto di §e" + d.nomi(letto == 1) + "§a! Ora uccidilo!");
            return;
        }
        String k = Duello.chiave(b);
        if (!d.piazzati.remove(k)) { e.setCancelled(true); }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawnMob(CreatureSpawnEvent e) {
        Location l = e.getLocation();
        if (spawnManichino) return;
        if (l != null && l.getWorld() != null && l.getWorld().getName().equals(MONDO)) e.setCancelled(true);
    }

    // ================== RINASCITA CON 3 SECONDI ==================

    /** Lo rende spettatore sopra l'arena, conto alla rovescia di 3 secondi, poi rinasce e si gioca subito. */
    private void rinasciDopo(Duello d, Player p) {
        if (!inRinascita.add(p.getUniqueId())) return;
        boolean isA = d.isA(p.getUniqueId());
        for (PotionEffect ef : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(ef.getType());
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        Location vista = d.centro().add(0, 10, 0);
        vista.setPitch(50f);
        tp(p, vista);
        final int[] conto = {3};
        final org.bukkit.scheduler.BukkitTask[] t = new org.bukkit.scheduler.BukkitTask[1];
        t[0] = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!p.isOnline() || d.stato == Duello.Stato.FINE || !inRinascita.contains(p.getUniqueId())) {
                inRinascita.remove(p.getUniqueId());
                t[0].cancel();
                return;
            }
            if (conto[0] > 0) {
                titolo(p, "§c" + conto[0], "§7Rinasci tra " + conto[0] + (conto[0] == 1 ? " secondo" : " secondi"));
                suono(p, "minecraft:block.note_block.hat");
                conto[0]--;
                return;
            }
            t[0].cancel();
            inRinascita.remove(p.getUniqueId());
            p.setGameMode(GameMode.SURVIVAL);
            guarisci(p);
            tp(p, d.spawnPer(p));
            d.kit.dai(p, isA);
            p.setFallDistance(0);
            try { p.setNoDamageTicks(0); } catch (Throwable ignored) { }
            titolo(p, "§a§lVIA!", "§7" + d.kit.nome);
            suono(p, "minecraft:entity.player.levelup");
        }, 0L, 20L);
    }

    /** The Bridge: punto segnato. A 3 punti vince, altrimenti si riparte dalle basi. */
    private void punto(Duello d, Player p) {
        boolean isA = d.isA(p.getUniqueId());
        int punti = isA ? ++d.puntiA : ++d.puntiB;
        String tab = "§c" + d.puntiA + " §8- §9" + d.puntiB;
        if (punti >= 3) { finisci(d, p.getUniqueId(), p.getName() + " ha segnato 3 punti (" + d.puntiA + "-" + d.puntiB + ")"); return; }
        for (Player o : d.tutti()) {
            titolo(o, (isA ? "§c" : "§9") + p.getName() + " ha segnato!", tab);
            suono(o, "minecraft:entity.firework_rocket.blast");
        }
        // nuovo round: tutti alla base, vita piena, kit nuovo, 3 secondi fermi
        d.stato = Duello.Stato.PREPARAZIONE;
        d.conto = 3;
        for (Player o : d.tutti()) {
            boolean oA = d.isA(o.getUniqueId());
            inRinascita.remove(o.getUniqueId());
            if (o.isDead()) continue;
            o.setGameMode(GameMode.SURVIVAL);
            for (PotionEffect ef : new ArrayList<>(o.getActivePotionEffects())) o.removePotionEffect(ef.getType());
            guarisci(o);
            tp(o, d.spawnPer(o));
            d.kit.dai(o, oA);
            blocca(o);
        }
    }

    private void rinasciSubito(Player p) {
        if (!p.isOnline() || !p.isDead()) return;
        try {
            Object sp = p.getClass().getMethod("spigot").invoke(p);
            sp.getClass().getMethod("respawn").invoke(sp);
        } catch (Throwable ignored) { }
    }

    /** 0 = fuori, 1 = dentro la porta di A, 2 = dentro la porta di B */
    private static int portaBridge(Duello d, Location l) {
        if (l.getY() > d.y + 0.3 || l.getY() < d.y - 3) return 0;
        int x = (int) Math.floor(l.getX()) - d.cx, z = (int) Math.floor(l.getZ());
        if (Math.abs(x) > 1) return 0;
        int zA = -Arena.BRIDGE_Z - 2, zB = Arena.BRIDGE_Z + 2;
        if (Math.abs(z - zA) <= 1) return 1;
        if (Math.abs(z - zB) <= 1) return 2;
        return 0;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortale(org.bukkit.event.player.PlayerPortalEvent e) {
        Location da = e.getFrom();
        if (da != null && da.getWorld() != null && da.getWorld().getName().equals(MONDO)) e.setCancelled(true);
    }

    // ================== SOUP ==================

    @EventHandler(priority = EventPriority.HIGH)
    public void onZuppa(org.bukkit.event.player.PlayerInteractEvent e) {
        Player p = e.getPlayer();
        Duello d = inDuello.get(p.getUniqueId());
        if (d == null || !d.kit.soup() || d.stato != Duello.Stato.COMBATTIMENTO) return;
        org.bukkit.event.block.Action az = e.getAction();
        if (az != org.bukkit.event.block.Action.RIGHT_CLICK_AIR && az != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) return;
        ItemStack mano = p.getInventory().getItemInMainHand();
        if (mano == null || mano.getType() != Material.matchMaterial("mushroom_stew")) return;
        e.setCancelled(true);
        double max = 20.0;
        if (p.getHealth() >= max) return;
        p.setHealth(Math.min(max, p.getHealth() + 7.0));
        p.getInventory().setItemInMainHand(ItemStack.of(Material.matchMaterial("bowl"), 1));
        suono(p, "minecraft:entity.generic.drink");
    }

    // ================== SPETTATORI ==================

    private void spec(Player p, String nome) {
        if (nome == null || nome.equalsIgnoreCase("esci") || nome.equalsIgnoreCase("leave")) {
            if (spettatori.containsKey(p.getUniqueId())) { esciSpec(p, true); }
            else p.sendMessage(P + "§eUso: §f/spec <giocatore> §7- guarda il suo duel. §f/spec §7per uscire.");
            return;
        }
        if (inDuello.containsKey(p.getUniqueId()) || inAttesa.contains(p.getUniqueId())) { p.sendMessage(P + "§cSei in un duel!"); return; }
        if (inCombattimento(p) && !spettatori.containsKey(p.getUniqueId())) { p.sendMessage(P + "§cSei in combattimento."); return; }
        Player t = Bukkit.getPlayerExact(nome);
        if (t == null) { p.sendMessage(P + "§cIl giocatore §f" + nome + " §cnon è online."); return; }
        Duello d = inDuello.get(t.getUniqueId());
        if (d == null || d.stato == Duello.Stato.FINE) { p.sendMessage(P + "§f" + t.getName() + " §cnon sta facendo un duel."); return; }
        Spettatore vecchio = spettatori.get(p.getUniqueId());
        Location prima = vecchio != null ? vecchio.prima : p.getLocation();
        GameMode modo = vecchio != null ? vecchio.modo : p.getGameMode();
        spettatori.put(p.getUniqueId(), new Spettatore(d, prima, modo));
        p.closeInventory();
        p.setGameMode(GameMode.SPECTATOR);
        Location vista = d.centro().add(0, 8, 0);
        vista.setPitch(35f);
        tp(p, vista);
        try {
            WorldBorder wb = Bukkit.createWorldBorder();
            wb.setCenter(d.cx + 0.5, 0.5);
            wb.setSize(d.raggioBordo() * 2 + 1);
            wb.setWarningDistance(0);
            p.setWorldBorder(wb);
        } catch (Throwable ignored) { }
        p.sendMessage(P + "Stai guardando §e" + d.nomi(true) + " §7vs §e" + d.nomi(false) + " §7(§f" + d.kit.nome + "§7). Scrivi §f/spec §7per uscire.");
    }

    private void esciSpec(Player p, boolean messaggio) {
        Spettatore s = spettatori.remove(p.getUniqueId());
        if (s == null) return;
        try { p.setWorldBorder(null); } catch (Throwable ignored) { }
        Location l = s.prima != null && s.prima.getWorld() != null ? s.prima : spawnPrincipale();
        tp(p, l);
        p.setGameMode(s.modo != null ? s.modo : GameMode.SURVIVAL);
        if (messaggio) p.sendMessage(P + "Hai smesso di guardare il duel.");
    }

    // ================== UTILITÀ ==================

    private static Component cliccabile(String testo, TextColor colore, String comando) {
        Component c = Component.text(testo, colore);
        try {
            Class<?> ce = Class.forName("net.kyori.adventure.text.event.ClickEvent");
            Object ev = ce.getMethod("runCommand", String.class).invoke(null, comando);
            Method m = Component.class.getMethod("clickEvent", ce);
            Object r = m.invoke(c, ev);
            if (r instanceof Component rc) c = rc;
        } catch (Throwable ignored) { }
        return c;
    }

    private static void titolo(Player p, String grande, String piccolo) {
        try { p.showTitle(Title.title(Component.text(legacyToPlain(grande), colore(grande)), Component.text(legacyToPlain(piccolo), colore(piccolo)))); }
        catch (Throwable ignored) { }
    }

    private static String legacyToPlain(String s) { return s.replaceAll("§.", ""); }

    private static TextColor colore(String s) {
        if (s.startsWith("§a")) return NamedTextColor.GREEN;
        if (s.startsWith("§c")) return NamedTextColor.RED;
        if (s.startsWith("§e")) return NamedTextColor.YELLOW;
        if (s.startsWith("§6")) return NamedTextColor.GOLD;
        return NamedTextColor.GRAY;
    }

    private static void suono(Player p, String s) {
        try { p.playSound(p.getLocation(), s, 1f, 1f); } catch (Throwable ignored) { }
    }
}
