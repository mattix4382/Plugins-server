package it.ruoli;

import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import org.bukkit.event.player.PlayerJoinEvent;

public final class RuoliPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    final Map<String, Integer> ordine = new java.util.concurrent.ConcurrentHashMap<>(); // nome -> posizione del grado
    private boolean conTab; // i nomi nel tab li scrive il plugin TAB, che legge le rank da qui
    final Map<String, String> tags = new java.util.concurrent.ConcurrentHashMap<>(); // nome minuscolo -> "§4§l[Owner] §f"

    @Override
    public void onEnable() {
        saveDefaultConfig();
        migra();
        migra2();
        load();
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) try {
            boolean ok = new Segnaposto(this).register();
            conTab = ok && Bukkit.getPluginManager().getPlugin("TAB") != null;
            getLogger().info(ok ? "Rank collegate al tab e allo scoreboard." : "Rank non collegate a PlaceholderAPI.");
        } catch (Throwable t) { getLogger().warning("PlaceholderAPI non collegato: " + t); }
        // il tab a volte viene riscritto da altri plugin: lo rimetto ogni 5 secondi
        Bukkit.getScheduler().runTaskTimer(this, () -> { for (Player p : Bukkit.getOnlinePlayers()) apply(p); }, 100L, 100L);
        Bukkit.getPluginManager().registerEvents(this, this);
        for (Player p : Bukkit.getOnlinePlayers()) apply(p);
    }

    // vecchio config (ruoli: nome: colore/ruolo) -> nuovo (gradi + giocatori)
    private void migra() {
        var c = getConfig();
        if (c.contains("gradi")) return;
        String[][] def = {{"owner","Owner","&4&l"},{"admin","Admin","&5&l"},{"dev","Dev","&1&l"},{"consiglio","Consiglio","&3&l"}};
        for (String[] d : def) { c.set("gradi." + d[0] + ".tag", d[1]); c.set("gradi." + d[0] + ".colore", d[2]); }
        ConfigurationSection old = c.getConfigurationSection("ruoli");
        if (old != null) for (String name : old.getKeys(false)) {
            String ruolo = old.getString(name + ".ruolo"); if (ruolo == null || ruolo.isEmpty()) continue;
            String r = ruolo.toLowerCase();
            String g;
            if (r.startsWith("dev")) g = "dev";
            else if (r.equals("founder") || r.equals("owner")) g = "owner";
            else if (r.equals("admin")) g = "admin";
            else if (r.equals("consiglio")) g = "consiglio";
            else { g = r.replaceAll("[^a-z0-9_]", ""); if (g.isEmpty()) continue;
                c.set("gradi." + g + ".tag", ruolo); c.set("gradi." + g + ".colore", "&8&l"); }
            c.set("giocatori." + name, g);
        }
        c.set("ruoli", null);
        saveConfig();
    }

    // v2: rank solo nel tab -> FOUNDER, DEV, MOD
    private void migra2() {
        var c = getConfig();
        if (c.getInt("versione") >= 2) return;
        c.set("gradi", null);
        c.set("gradi.founder.tag", "FOUNDER"); c.set("gradi.founder.colore", "&4&l");
        c.set("gradi.dev.tag", "DEV"); c.set("gradi.dev.colore", "&5&l");
        c.set("gradi.mod.tag", "MOD"); c.set("gradi.mod.colore", "&1&l");
        c.set("giocatori", null);
        c.set("giocatori._D4NYY_", "founder");
        c.set("giocatori.Mattix4382", "dev");
        c.set("giocatori.Zynx_mc122", "mod");
        c.set("versione", 2);
        saveConfig();
    }

    private void load() {
        tags.clear(); ordine.clear();
        var c = getConfig();
        ConfigurationSection gr = c.getConfigurationSection("gradi");
        List<String> lista = gr == null ? List.of() : new ArrayList<>(gr.getKeys(false));
        ConfigurationSection gi = c.getConfigurationSection("giocatori");
        if (gi == null) return;
        for (String name : gi.getKeys(false)) {
            String g = gi.getString(name); if (g == null) continue;
            String t = tag(g.toLowerCase()); if (t == null) continue;
            tags.put(nome(name).toLowerCase(), t); ordine.put(nome(name).toLowerCase(), lista.indexOf(g.toLowerCase()) + 1);
        }
    }

    private String tag(String g) {
        var c = getConfig();
        String testo = c.getString("gradi." + g + ".tag");
        if (testo == null) return null;
        String col = c.getString("gradi." + g + ".colore"); if (col == null) col = "&8";
        return col.replace('&', '§') + testo;
    }

    private void apply(Player p) {
        String t = tags.get(p.getName().toLowerCase());
        // solo nel tab: nome normale e di fianco il rank colorato
        String n = t == null ? p.getName() : p.getName() + " " + t;
        try { if (!p.getName().equals(p.getDisplayName()) && p.getDisplayName().contains("[")) p.setDisplayName(p.getName()); } catch (Throwable ignored) { }
        if (!conTab) p.setPlayerListName(n);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { apply(event.getPlayer()); }

    private boolean staff(CommandSender s) {
        String n = s.getName().toLowerCase();
        return s.hasPermission("ruoli.admin") || n.equals("mattix4382") || n.equals("_d4nyy_");
    }

    private void ricarica() { load(); for (Player p : Bukkit.getOnlinePlayers()) apply(p); }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] a) {
        if (!staff(sender)) { sender.sendMessage("§cNon hai il permesso per usare questo comando."); return true; }
        var c = getConfig();
        String sub = a.length > 0 ? a[0].toLowerCase() : "";
        switch (sub) {
            case "reload" -> { reloadConfig(); migra(); ricarica(); sender.sendMessage("§aRuoli ricaricati (" + tags.size() + ")."); }
            case "set" -> {
                if (a.length < 3) { sender.sendMessage("§eUso: /ruoli set <giocatore> <grado>"); return true; }
                String g = a[2].toLowerCase();
                if (!c.contains("gradi." + g)) { sender.sendMessage("§cGrado inesistente. Gradi: " + gradi()); return true; }
                togliNome(a[1]); c.set("giocatori." + chiave(a[1]), g); saveConfig(); ricarica();
                sender.sendMessage("§a" + a[1] + " ora è " + tag(g).replace(" §f", ""));
            }
            case "togli" -> {
                if (a.length < 2) { sender.sendMessage("§eUso: /ruoli togli <giocatore>"); return true; }
                togliNome(a[1]); saveConfig(); ricarica(); sender.sendMessage("§aGrado tolto a " + a[1]);
            }
            case "grado" -> {
                if (a.length < 4) { sender.sendMessage("§eUso: /ruoli grado <nome> <colore es. &4&l> <tag>"); return true; }
                String g = a[1].toLowerCase();
                c.set("gradi." + g + ".colore", a[2]);
                c.set("gradi." + g + ".tag", String.join(" ", Arrays.copyOfRange(a, 3, a.length)));
                saveConfig(); ricarica(); sender.sendMessage("§aGrado salvato: " + tag(g).replace(" §f", ""));
            }
            case "lista" -> {
                sender.sendMessage("§eGradi: " + gradi());
                ConfigurationSection gi = c.getConfigurationSection("giocatori");
                if (gi != null) for (String n : gi.getKeys(false)) sender.sendMessage("§7- §f" + nome(n) + " §7→ " + gi.getString(n));
            }
            default -> sender.sendMessage("§eUso: /ruoli set|togli|grado|lista|reload");
        }
        return true;
    }

    /** i nomi Bedrock cominciano col punto, che nel config vuol dire "sottocartella": lo salvo come % */
    private static String chiave(String nome) { return nome.replace('.', '%'); }
    private static String nome(String chiave) { return chiave.replace('%', '.'); }

    private void togliNome(String name) {
        ConfigurationSection gi = getConfig().getConfigurationSection("giocatori");
        if (gi == null) return;
        for (String n : new ArrayList<>(gi.getKeys(false))) if (nome(n).equalsIgnoreCase(name)) gi.set(n, null);
    }

    private String gradi() {
        ConfigurationSection s = getConfig().getConfigurationSection("gradi");
        if (s == null) return "-";
        StringBuilder b = new StringBuilder();
        for (String g : s.getKeys(false)) b.append(tag(g)).append("§7(").append(g).append(") ");
        return b.toString();
    }
}
