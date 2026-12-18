package it.team;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Team / clan semplici.
 * /team crea <nome> | invita <giocatore> | accetta [team] | rifiuta | esci | caccia <giocatore>
 * /team sciogli | info [team] | lista | pvp | capo <giocatore>
 * /tc <messaggio>  - chat del team
 * Nello stesso team non ci si può colpire (si può riattivare con /team pvp).
 */
public final class TeamPlugin extends JavaPlugin implements Listener {

    private static final String P = "§b§l⚑ §r";
    private static final int MAX_MEMBRI = 8;
    private static final long SCADENZA_INVITO = 5 * 60 * 1000L;

    static final class Team {
        String nome;
        UUID capo;
        final LinkedHashMap<UUID, String> membri = new LinkedHashMap<>(); // uuid -> ultimo nome visto
        boolean pvp = false;
        long creato = System.currentTimeMillis();
        String colore = "§3";
        String tag() { return colore + nome; }
    }

    /** solo colori scuri */
    private static final LinkedHashMap<String, String> COLORI = new LinkedHashMap<>();
    static {
        COLORI.put("blu", "§1"); COLORI.put("verde", "§2"); COLORI.put("ciano", "§3"); COLORI.put("rosso", "§4");
        COLORI.put("viola", "§5"); COLORI.put("grigio", "§8"); COLORI.put("nero", "§0");
    }

    private record Invito(String team, long quando) { }

    private final Map<String, Team> team = new HashMap<>();        // nome minuscolo -> team
    private final Map<UUID, Team> diChi = new HashMap<>();          // giocatore -> team
    private final Map<UUID, Invito> inviti = new HashMap<>();
    private final Map<UUID, Invito> richieste = new HashMap<>();    // chi chiede di entrare -> team
    private File file;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        file = new File(getDataFolder(), "team.txt");
        carica();
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() { salva(); }

    // ================== COMANDI ==================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            if (args.length > 0 && args[0].equalsIgnoreCase("lista")) lista(sender);
            else sender.sendMessage("Solo i giocatori possono usare /team.");
            return true;
        }
        if (command.getName().equalsIgnoreCase("tc")) { chat(p, String.join(" ", args)); return true; }
        if (args.length == 0) { Team t = diChi.get(p.getUniqueId()); if (t == null) aiuto(p); else info(p, t); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String a1 = args.length > 1 ? args[1] : null;
        switch (sub) {
            case "crea", "create" -> crea(p, a1);
            case "invita", "invite" -> invita(p, a1);
            case "entra", "join" -> entra(p, a1);
            case "accetta", "accept" -> accetta(p, a1);
            case "rifiuta", "deny" -> rifiuta(p, a1);
            case "colore", "color" -> colore(p, a1);
            case "esci", "leave" -> esci(p);
            case "caccia", "kick" -> caccia(p, a1);
            case "sciogli", "disband" -> sciogli(p, a1 != null && a1.equalsIgnoreCase("conferma"));
            case "info" -> {
                Team t = a1 == null ? diChi.get(p.getUniqueId()) : trova(a1);
                if (t == null) p.sendMessage(P + "§c" + (a1 == null ? "Non sei in un team." : "Team non trovato."));
                else info(p, t);
            }
            case "lista", "list" -> lista(p);
            case "pvp" -> pvp(p);
            case "capo", "leader" -> capo(p, a1);
            case "chat" -> chat(p, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            default -> aiuto(p);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (command.getName().equalsIgnoreCase("tc")) return out;
        if (args.length == 1) {
            String s = args[0].toLowerCase(Locale.ROOT);
            for (String x : new String[]{"crea", "entra", "invita", "accetta", "rifiuta", "esci", "caccia", "sciogli", "info", "lista", "pvp", "capo", "colore", "chat"})
                if (x.startsWith(s)) out.add(x);
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("invita")) {
                for (Player o : Bukkit.getOnlinePlayers()) if (!diChi.containsKey(o.getUniqueId())) out.add(o.getName());
            } else if (sub.equals("caccia") || sub.equals("capo")) {
                if (sender instanceof Player p && diChi.get(p.getUniqueId()) != null)
                    for (Map.Entry<UUID, String> m : diChi.get(p.getUniqueId()).membri.entrySet())
                        if (!m.getKey().equals(p.getUniqueId())) out.add(m.getValue());
            } else if (sub.equals("colore")) {
                out.addAll(COLORI.keySet());
            } else if (sub.equals("entra") || sub.equals("join")) {
                for (Team t : team.values()) out.add(t.nome);
            } else if ((sub.equals("accetta") || sub.equals("rifiuta")) && sender instanceof Player p && diChi.get(p.getUniqueId()) != null) {
                Team mio = diChi.get(p.getUniqueId());
                for (Map.Entry<UUID, Invito> e : richieste.entrySet()) if (e.getValue().team().equalsIgnoreCase(mio.nome)) {
                    Player o = Bukkit.getPlayer(e.getKey()); if (o != null) out.add(o.getName());
                }
            } else if (sub.equals("info")) {
                for (Team t : team.values()) out.add(t.nome);
            } else if (sub.equals("accetta") && sender instanceof Player p && inviti.get(p.getUniqueId()) != null) {
                out.add(inviti.get(p.getUniqueId()).team());
            }
        }
        return out;
    }

    private void aiuto(Player p) {
        p.sendMessage("§b§l⚑ TEAM ⚑");
        p.sendMessage("§e/team crea <nome> §7- crea un team");
        p.sendMessage("§e/team entra <team> §7- chiedi al capo di entrare");
        p.sendMessage("§e/team invita <giocatore> §7- invita qualcuno");
        p.sendMessage("§e/team accetta §7- entra nel team che ti ha invitato");
        p.sendMessage("§e/team info [team] §7- membri del team");
        p.sendMessage("§e/team lista §7- tutti i team");
        p.sendMessage("§e/tc <messaggio> §7- scrivi solo al tuo team");
        p.sendMessage("§e/team esci §7- lascia il team");
        p.sendMessage("§7Capo: §e/team accetta <giocatore>, /team rifiuta <giocatore>, /team colore, /team caccia, /team capo, /team pvp, /team sciogli");
        p.sendMessage("§7Nello stesso team non vi fate danno. Massimo §f" + MAX_MEMBRI + " §7giocatori.");
    }

    private void crea(Player p, String nome) {
        if (diChi.containsKey(p.getUniqueId())) { p.sendMessage(P + "§cSei già in un team. Prima esci con §f/team esci§c."); return; }
        if (nome == null) { p.sendMessage(P + "§eUso: /team crea <nome>"); return; }
        if (!nome.matches("[A-Za-z0-9_]{3,12}")) { p.sendMessage(P + "§cIl nome deve avere da 3 a 12 lettere o numeri (senza spazi)."); return; }
        if (trova(nome) != null) { p.sendMessage(P + "§cEsiste già un team con questo nome."); return; }
        Team t = new Team();
        t.nome = nome;
        t.capo = p.getUniqueId();
        t.membri.put(p.getUniqueId(), p.getName());
        team.put(nome.toLowerCase(Locale.ROOT), t);
        diChi.put(p.getUniqueId(), t);
        salva();
        p.sendMessage(P + "§aHai creato il team " + t.tag() + "§a! Cambia colore con §f/team colore§a. Invita gli amici con §f/team invita <giocatore>§a.");
        suono(p, "minecraft:ui.toast.challenge_complete");
    }

    private void invita(Player p, String nome) {
        Team t = diChi.get(p.getUniqueId());
        if (t == null) { p.sendMessage(P + "§cNon sei in un team."); return; }
        if (!t.capo.equals(p.getUniqueId())) { p.sendMessage(P + "§cSolo il capo può invitare."); return; }
        if (nome == null) { p.sendMessage(P + "§eUso: /team invita <giocatore>"); return; }
        Player o = Bukkit.getPlayerExact(nome);
        if (o == null) { p.sendMessage(P + "§cIl giocatore §f" + nome + " §cnon è online."); return; }
        if (diChi.containsKey(o.getUniqueId())) { p.sendMessage(P + "§c" + o.getName() + " è già in un team."); return; }
        if (t.membri.size() >= MAX_MEMBRI) { p.sendMessage(P + "§cIl team è pieno (" + MAX_MEMBRI + ")."); return; }
        inviti.put(o.getUniqueId(), new Invito(t.nome, System.currentTimeMillis()));
        p.sendMessage(P + "§aInvito mandato a §f" + o.getName() + "§a.");
        o.sendMessage(P + "§e" + p.getName() + " §7ti invita nel team §b" + t.nome + "§7.");
        o.sendMessage(P + "§7Scrivi §a/team accetta §7per entrare o §c/team rifiuta§7. Scade tra 5 minuti.");
        suono(o, "minecraft:entity.experience_orb.pickup");
    }

    /** /team entra <team>: manda una richiesta al capo */
    private void entra(Player p, String nome) {
        if (diChi.containsKey(p.getUniqueId())) { p.sendMessage(P + "§cSei già in un team."); return; }
        if (nome == null) { p.sendMessage(P + "§eUso: /team entra <team>"); return; }
        Team t = trova(nome);
        if (t == null) { p.sendMessage(P + "§cTeam non trovato."); return; }
        Invito inv = inviti.get(p.getUniqueId());
        if (inv != null && inv.team().equalsIgnoreCase(t.nome) && System.currentTimeMillis() - inv.quando() <= SCADENZA_INVITO) { accetta(p, t.nome); return; }
        if (t.membri.size() >= MAX_MEMBRI) { p.sendMessage(P + "§cIl team è pieno."); return; }
        Player capo = Bukkit.getPlayer(t.capo);
        if (capo == null) { p.sendMessage(P + "§cIl capo del team §b" + t.nome + " §cnon è online. Riprova quando c'è."); return; }
        richieste.put(p.getUniqueId(), new Invito(t.nome, System.currentTimeMillis()));
        p.sendMessage(P + "§aRichiesta mandata al capo di " + t.tag() + "§a. Aspetta che accetti.");
        capo.sendMessage(P + "§e" + p.getName() + " §7vuole entrare nel tuo team.");
        capo.sendMessage(P + "§7Scrivi §a/team accetta " + p.getName() + " §7oppure §c/team rifiuta " + p.getName() + "§7. Scade tra 5 minuti.");
        suono(capo, "minecraft:entity.experience_orb.pickup");
    }

    private void rifiuta(Player p, String nome) {
        Team t = diChi.get(p.getUniqueId());
        if (t != null && t.capo.equals(p.getUniqueId()) && nome != null) {
            Player o = Bukkit.getPlayerExact(nome);
            Invito r = o == null ? null : richieste.get(o.getUniqueId());
            if (r == null || !r.team().equalsIgnoreCase(t.nome)) { p.sendMessage(P + "§c" + nome + " non ha chiesto di entrare."); return; }
            richieste.remove(o.getUniqueId());
            p.sendMessage(P + "§7Richiesta di §f" + o.getName() + " §7rifiutata.");
            o.sendMessage(P + "§cIl capo di " + t.tag() + " §cha rifiutato la tua richiesta.");
            return;
        }
        inviti.remove(p.getUniqueId());
        p.sendMessage(P + "§7Invito rifiutato.");
    }

    private void colore(Player p, String nome) {
        Team t = diChi.get(p.getUniqueId());
        if (t == null || !t.capo.equals(p.getUniqueId())) { p.sendMessage(P + "§cSolo il capo può cambiare il colore."); return; }
        String c = nome == null ? null : COLORI.get(nome.toLowerCase(Locale.ROOT));
        if (c == null) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> e : COLORI.entrySet()) sb.append(e.getValue()).append(e.getKey()).append(" ");
            p.sendMessage(P + "§eUso: /team colore <colore> §7- colori: " + sb.toString().trim());
            return;
        }
        t.colore = c;
        salva();
        manda(t, P + "§7Nuovo colore del team: " + t.tag());
    }

    private void accetta(Player p, String nome) {
        Team mio = diChi.get(p.getUniqueId());
        if (mio != null && mio.capo.equals(p.getUniqueId()) && nome != null) {
            // il capo accetta chi ha chiesto di entrare
            Player o = Bukkit.getPlayerExact(nome);
            Invito r = o == null ? null : richieste.get(o.getUniqueId());
            if (r == null || !r.team().equalsIgnoreCase(mio.nome) || System.currentTimeMillis() - r.quando() > SCADENZA_INVITO) {
                p.sendMessage(P + "§c" + nome + " non ha una richiesta valida (o non è online)."); return;
            }
            richieste.remove(o.getUniqueId());
            if (diChi.containsKey(o.getUniqueId())) { p.sendMessage(P + "§c" + o.getName() + " è già in un team."); return; }
            if (mio.membri.size() >= MAX_MEMBRI) { p.sendMessage(P + "§cIl team è pieno."); return; }
            mio.membri.put(o.getUniqueId(), o.getName());
            diChi.put(o.getUniqueId(), mio);
            salva();
            manda(mio, P + "§a" + o.getName() + " §7è entrato nel team!");
            return;
        }
        if (diChi.containsKey(p.getUniqueId())) { p.sendMessage(P + "§cSei già in un team."); return; }
        Invito i = inviti.get(p.getUniqueId());
        if (i == null || System.currentTimeMillis() - i.quando() > SCADENZA_INVITO) { inviti.remove(p.getUniqueId()); p.sendMessage(P + "§cNon hai inviti validi."); return; }
        if (nome != null && !nome.equalsIgnoreCase(i.team())) { p.sendMessage(P + "§cNon hai un invito da quel team."); return; }
        Team t = trova(i.team());
        inviti.remove(p.getUniqueId());
        if (t == null) { p.sendMessage(P + "§cQuel team non esiste più."); return; }
        if (t.membri.size() >= MAX_MEMBRI) { p.sendMessage(P + "§cIl team è pieno."); return; }
        t.membri.put(p.getUniqueId(), p.getName());
        diChi.put(p.getUniqueId(), t);
        salva();
        manda(t, P + "§a" + p.getName() + " §7è entrato nel team!");
    }

    private void esci(Player p) {
        Team t = diChi.get(p.getUniqueId());
        if (t == null) { p.sendMessage(P + "§cNon sei in un team."); return; }
        if (t.capo.equals(p.getUniqueId())) {
            if (t.membri.size() == 1) { sciogli(p, true); return; }
            p.sendMessage(P + "§cSei il capo. Prima passa il capo con §f/team capo <giocatore>§c oppure §f/team sciogli§c.");
            return;
        }
        t.membri.remove(p.getUniqueId());
        diChi.remove(p.getUniqueId());
        salva();
        p.sendMessage(P + "§7Sei uscito dal team §b" + t.nome + "§7.");
        manda(t, P + "§c" + p.getName() + " §7è uscito dal team.");
    }

    private void caccia(Player p, String nome) {
        Team t = diChi.get(p.getUniqueId());
        if (t == null || !t.capo.equals(p.getUniqueId())) { p.sendMessage(P + "§cSolo il capo può cacciare."); return; }
        if (nome == null) { p.sendMessage(P + "§eUso: /team caccia <giocatore>"); return; }
        UUID u = membro(t, nome);
        if (u == null) { p.sendMessage(P + "§c" + nome + " non è nel tuo team."); return; }
        if (u.equals(p.getUniqueId())) { p.sendMessage(P + "§cNon puoi cacciare te stesso."); return; }
        String n = t.membri.remove(u);
        diChi.remove(u);
        salva();
        manda(t, P + "§c" + n + " §7è stato cacciato dal team.");
        Player o = Bukkit.getPlayer(u);
        if (o != null) o.sendMessage(P + "§cSei stato cacciato dal team §b" + t.nome + "§c.");
    }

    private void sciogli(Player p, boolean conferma) {
        Team t = diChi.get(p.getUniqueId());
        if (t == null || !t.capo.equals(p.getUniqueId())) { p.sendMessage(P + "§cSolo il capo può sciogliere il team."); return; }
        if (!conferma) { p.sendMessage(P + "§eSicuro? Scrivi §f/team sciogli conferma §eper eliminare il team."); return; }
        manda(t, P + "§cIl team §b" + t.nome + " §cè stato sciolto.");
        for (UUID u : t.membri.keySet()) diChi.remove(u);
        team.remove(t.nome.toLowerCase(Locale.ROOT));
        salva();
    }

    private void capo(Player p, String nome) {
        Team t = diChi.get(p.getUniqueId());
        if (t == null || !t.capo.equals(p.getUniqueId())) { p.sendMessage(P + "§cSolo il capo può farlo."); return; }
        if (nome == null) { p.sendMessage(P + "§eUso: /team capo <giocatore>"); return; }
        UUID u = membro(t, nome);
        if (u == null || u.equals(p.getUniqueId())) { p.sendMessage(P + "§c" + nome + " non è nel tuo team."); return; }
        t.capo = u;
        salva();
        manda(t, P + "§e" + t.membri.get(u) + " §7è il nuovo capo del team!");
    }

    private void pvp(Player p) {
        Team t = diChi.get(p.getUniqueId());
        if (t == null || !t.capo.equals(p.getUniqueId())) { p.sendMessage(P + "§cSolo il capo può cambiarlo."); return; }
        t.pvp = !t.pvp;
        salva();
        manda(t, P + "§7PvP tra compagni: " + (t.pvp ? "§aattivo" : "§cspento"));
    }

    private void info(CommandSender s, Team t) {
        s.sendMessage("§b§l⚑ Team " + t.tag() + " §7(" + t.membri.size() + "/" + MAX_MEMBRI + ")");
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<UUID, String> m : t.membri.entrySet()) {
            boolean online = Bukkit.getPlayer(m.getKey()) != null;
            if (sb.length() > 0) sb.append("§7, ");
            sb.append(online ? "§a" : "§8").append(m.getKey().equals(t.capo) ? "★" : "").append(m.getValue());
        }
        s.sendMessage("§7Membri: " + sb);
        s.sendMessage("§7PvP tra compagni: " + (t.pvp ? "§aattivo" : "§cspento") + " §8| §a● online §8● offline §e★ capo");
    }

    private void lista(CommandSender s) {
        List<Team> l = new ArrayList<>(team.values());
        l.sort((a, b) -> b.membri.size() - a.membri.size());
        s.sendMessage("§b§l⚑ TEAM DEL SERVER ⚑");
        if (l.isEmpty()) { s.sendMessage("§7Nessun team. Creane uno con §f/team crea <nome>"); return; }
        for (Team t : l) {
            int on = 0;
            for (UUID u : t.membri.keySet()) if (Bukkit.getPlayer(u) != null) on++;
            s.sendMessage(t.tag() + " §7- " + t.membri.size() + " membri §8(§a" + on + " online§8) §7capo: §e" + t.membri.get(t.capo));
        }
    }

    private void chat(Player p, String msg) {
        Team t = diChi.get(p.getUniqueId());
        if (t == null) { p.sendMessage(P + "§cNon sei in un team."); return; }
        if (msg == null || msg.isBlank()) { p.sendMessage(P + "§eUso: /tc <messaggio>"); return; }
        manda(t, "§8[" + t.tag() + "§8] §f" + p.getName() + "§7: §f" + msg.replace('§', '&'));
    }

    // ================== NOME DEL TEAM NELLA CHAT ==================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(org.bukkit.event.player.AsyncPlayerChatEvent e) {
        Team t = diChi.get(e.getPlayer().getUniqueId());
        if (t == null) return;
        String f = e.getFormat();
        if (f == null) return;
        e.setFormat("§8[" + t.tag() + "§8] §r" + f.replace("%", "%%").replace("%%1$s", "%1$s").replace("%%2$s", "%2$s"));
    }

    // ================== NO DANNO TRA COMPAGNI ==================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDanno(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player vittima)) return;
        Player attaccante = chi(e.getDamager());
        if (attaccante == null || attaccante.equals(vittima)) return;
        if (vittima.getWorld().getName().equals("duelli")) return; // nei duel conta sempre
        Team t = diChi.get(vittima.getUniqueId());
        if (t == null || t.pvp || diChi.get(attaccante.getUniqueId()) != t) return;
        e.setCancelled(true);
    }

    private static Player chi(Entity d) {
        if (d instanceof Player p) return p;
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    // ================== UTILI ==================

    private Team trova(String nome) { return nome == null ? null : team.get(nome.toLowerCase(Locale.ROOT)); }

    private static UUID membro(Team t, String nome) {
        for (Map.Entry<UUID, String> m : t.membri.entrySet()) if (m.getValue().equalsIgnoreCase(nome)) return m.getKey();
        return null;
    }

    private void manda(Team t, String msg) {
        for (UUID u : t.membri.keySet()) {
            Player o = Bukkit.getPlayer(u);
            if (o != null) { o.sendMessage(msg); t.membri.put(u, o.getName()); }
        }
    }

    private static void suono(Player p, String s) {
        try { p.playSound(p.getLocation(), s, 1f, 1f); } catch (Throwable ignored) { }
    }

    // File: una riga per team -> nome|capo|pvp|creato|uuid:nome,uuid:nome
    private void carica() {
        if (!file.exists()) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String riga;
            while ((riga = r.readLine()) != null) {
                String[] c = riga.split("\\|");
                if (c.length < 5) continue;
                try {
                    Team t = new Team();
                    t.nome = c[0];
                    t.capo = UUID.fromString(c[1]);
                    t.pvp = Boolean.parseBoolean(c[2]);
                    t.creato = Long.parseLong(c[3]);
                    for (String m : c[4].split(",")) {
                        int k = m.indexOf(':');
                        if (k < 0) continue;
                        UUID u = UUID.fromString(m.substring(0, k));
                        t.membri.put(u, m.substring(k + 1));
                        diChi.put(u, t);
                    }
                    if (c.length > 5 && c[5].length() == 2) t.colore = c[5];
                    if (!t.membri.isEmpty()) team.put(t.nome.toLowerCase(Locale.ROOT), t);
                } catch (Exception ignored) { }
            }
        } catch (IOException ignored) { }
    }

    private void salva() {
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            for (Team t : team.values()) {
                StringBuilder m = new StringBuilder();
                for (Map.Entry<UUID, String> e : t.membri.entrySet()) {
                    if (m.length() > 0) m.append(',');
                    m.append(e.getKey()).append(':').append(e.getValue());
                }
                w.write(t.nome + "|" + t.capo + "|" + t.pvp + "|" + t.creato + "|" + m + "|" + t.colore + "\n");
            }
        } catch (IOException ignored) { }
    }
}
