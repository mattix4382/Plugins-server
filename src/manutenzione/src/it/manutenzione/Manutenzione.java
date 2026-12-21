package it.manutenzione;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

/**
 * /manutenzione on  -> salva tutto e caccia fuori tutti tranne Mattix4382 e _D4NYY_. Chi prova a entrare vede "Il server e in manutenzione".
 * /manutenzione off -> tutti possono rientrare.
 * Lo stato resta anche dopo il riavvio.
 * In piu: salva i dati di tutti i giocatori online ogni minuto (meno perdite se il server si spegne male).
 */
public final class Manutenzione extends JavaPlugin implements Listener {

    static final Set<String> STAFF = new HashSet<>(Arrays.asList("mattix4382", "_d4nyy_"));
    static final String MSG = "§c§lIl server è in manutenzione\n§7Riprova tra poco.";
    /** possono entrare anche durante la manutenzione */
    static final Set<String> ENTRANO = new HashSet<>(Arrays.asList("mattix4382", "_d4nyy_", "zynx_mc122"));
    static final String P = "§6§lManutenzione §8» §r";
    private boolean attiva;

    @Override
    public void onEnable() {
        saveDefaultConfigSicuro();
        attiva = getConfig().getBoolean("attiva", false);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::salvaGiocatori, 1200L, 1200L);
        getLogger().info("Manutenzione: " + (attiva ? "ON" : "OFF"));
    }

    @Override
    public void onDisable() { salvaGiocatori(); }

    private void saveDefaultConfigSicuro() {
        if (!getConfig().contains("attiva")) { getConfig().set("attiva", false); saveConfig(); }
    }

    static boolean staff(String nome) {
        String n = nome.toLowerCase(Locale.ROOT);
        if (n.startsWith(".")) n = n.substring(1); // giocatori bedrock
        return STAFF.contains(n);
    }

    private void salvaGiocatori() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            try { p.saveData(); } catch (Throwable t) { getLogger().warning("Salvataggio di " + p.getName() + " fallito: " + t); }
        }
    }

    static boolean entra(String nome) {
        String n = nome.toLowerCase(Locale.ROOT);
        if (n.startsWith(".")) n = n.substring(1);
        return ENTRANO.contains(n);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(org.bukkit.event.player.AsyncPlayerPreLoginEvent e) {
        if (!attiva || entra(e.getName())) return;
        try { if (Bukkit.getOfflinePlayer(e.getUniqueId()).isOp()) return; } catch (Throwable ignored) { }
        e.disallow(org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.KICK_OTHER, MSG);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLogin(PlayerLoginEvent e) {
        if (!attiva) return;
        Player p = e.getPlayer();
        if (entra(p.getName()) || p.isOp()) return;
        e.disallow(PlayerLoginEvent.Result.KICK_OTHER, MSG);
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (s instanceof Player p && !(staff(p.getName()) || p.isOp())) { s.sendMessage(P + "§cNon puoi usare questo comando."); return true; }
        if (a.length == 0) { s.sendMessage(P + "§7Stato: " + (attiva ? "§cON" : "§aOFF") + " §7- uso: §f/manutenzione on|off"); return true; }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "on" -> {
                attiva = true; getConfig().set("attiva", true); saveConfig();
                salvaGiocatori();
                int n = 0;
                for (Player p : new ArrayList<Player>(Bukkit.getOnlinePlayers())) {
                    if (entra(p.getName()) || p.isOp()) continue;
                    p.kickPlayer(MSG); n++;
                }
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "save-all");
                s.sendMessage(P + "§cManutenzione ON. §7Cacciati: §f" + n + "§7. Dati salvati.");
                getLogger().info("Manutenzione ON da " + s.getName());
            }
            case "off" -> {
                attiva = false; getConfig().set("attiva", false); saveConfig();
                s.sendMessage(P + "§aManutenzione OFF. §7Tutti possono entrare.");
                getLogger().info("Manutenzione OFF da " + s.getName());
            }
            default -> s.sendMessage(P + "§7Uso: §f/manutenzione on|off");
        }
        return true;
    }
}
