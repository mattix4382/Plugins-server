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
    }

    private record Invito(String team, long quando) { }

    private final Map<String, Team> team = new HashMap<>();        // nome minuscolo -> team
    private final Map<UUID, Team> diChi = new HashMap<>();          // giocatore -> team
    private final Map<UUID, Invito> inviti = new HashMap<>();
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
            case "accetta", "accept", "entra", "join" -> accetta(p, a1);
            case "rifiuta", "deny" -> { inviti.remove(p.getUniqueId()); p.sendMessage(P + "§7Invito rifiutato."); }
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
            for (String x : new String[]{"crea", "invita", "accetta", "rifiuta", "esci", "caccia", "sciogli", "info", "lista", "pvp", "capo", "chat"})
                if (x.startsWith(s)) out.add(x);
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("invita")) {
                for (Player o : Bukkit.getOnlinePlayers()) if (!diChi.containsKey(o.getUniqueId())) out.add(o.getName());
            } else if (sub.equals("caccia") || sub.equals("capo")) {
                if (sender instanceof Player p && diChi.get(p.getUniqueId()) != null)
                    for (Map.Entry<UUID, String> m : diChi.get(p.getUniqueId()).membri.entrySet())
                        if (!m.getKey().equals(p.getUniqueId())) out.add(m.getValue());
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
        p.sendMessage("§e/team invita <giocatore> §7- invita qualcuno");
        p.sendMessage("§e/team accetta §7- entra nel team che ti ha invitato");
        p.sendMessage("§e/team info [team] §7- membri del team");
        p.sendMessage("§e/team lista §7- tutti i team");
        p.sendMessage("§e/tc <messaggio> §7- scrivi solo al tuo team");
        p.sendMessage("§e/team esci §7- lascia il team");
        p.sendMessage("§7Capo: §e/team caccia, /team capo, /team pvp, /team sciogli");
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
        p.sendMessage(P + "§aHai creato il team §b" + nome + "§a! Invita gli amici con §f/team invita <giocatore>§a.");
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

    private void accetta(Player p, String nome) {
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
        s.sendMessage("§b§l⚑ Team " + t.nome + " §7(" + t.membri.size() + "/" + MAX_MEMBRI + ")");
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
            s.sendMessage("§b" + t.nome + " §7- " + t.membri.size() + " membri §8(§a" + on + " online§8) §7capo: §e" + t.membri.get(t.capo));
        }
    }

    private void chat(Player p, String msg) {
        Team t = diChi.get(p.getUniqueId());
        if (t == null) { p.sendMessage(P + "§cNon sei in un team."); return; }
        if (msg == null || msg.isBlank()) { p.sendMessage(P + "§eUso: /tc <messaggio>"); return; }
        manda(t, "§b[" + t.nome + "] §f" + p.getName() + "§7: §f" + msg.replace('§', '&'));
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
                w.write(t.nome + "|" + t.capo + "|" + t.pvp + "|" + t.creato + "|" + m + "\n");
            }
        } catch (IOException ignored) { }
    }
}
