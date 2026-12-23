package it.teamdiscord;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class TeamDiscord extends JavaPlugin {
    private static final String P = "§9§lDiscord §r";
    private static final String BASE = """
            # TeamDiscord - incolla i 3 valori dopo il segno = , salva e riavvia il server.
            # Il token e' una password: non mostrarlo a nessuno e non metterlo su GitHub.
            token=
            id-server=
            id-canale-collega=
            link=https://discord.gg/USyD2eDbrU
            """;
    private Ponte ponte;
    private ScheduledExecutorService giro;
    private String link = "";

    @Override
    public void onEnable() {
        try {
            Path dir = getDataFolder().toPath();
            Files.createDirectories(dir);
            Path f = dir.resolve("config.txt");
            if (!Files.exists(f)) Files.writeString(f, BASE, StandardCharsets.UTF_8);
            Properties c = new Properties();
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) { c.load(r); }
            link = c.getProperty("link", "").trim();
            String token = c.getProperty("token", "").trim(), server = c.getProperty("id-server", "").trim(), canale = c.getProperty("id-canale-collega", "").trim();
            if (token.isEmpty() || !server.matches("\\d+") || !canale.matches("\\d+")) {
                getLogger().warning("Compila plugins/TeamDiscord/config.txt (token, id-server, id-canale-collega) e riavvia.");
                return;
            }
            ponte = new Ponte("https://discord.com/api/v10", token, server, canale,
                    dir.resolveSibling("Team").resolve("team.txt"), dir, getLogger()::warning, this::avvisa);
            giro = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "TeamDiscord"); t.setDaemon(true); return t; });
            giro.scheduleWithFixedDelay(ponte::giro, 10, 6, TimeUnit.SECONDS);
        } catch (Exception e) { getLogger().severe("TeamDiscord non parte: " + e.getMessage()); }
    }

    @Override
    public void onDisable() { if (giro != null) giro.shutdownNow(); }

    private void avvisa(UUID u, String msg) {
        Bukkit.getScheduler().runTask(this, () -> { Player p = Bukkit.getPlayer(u); if (p != null) p.sendMessage(P + msg); });
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!(s instanceof Player p)) { s.sendMessage("Solo i giocatori possono usarlo."); return true; }
        if (ponte == null) { p.sendMessage(P + "§cNon è ancora attivo. Avvisa lo staff."); return true; }
        if (cmd.getName().equalsIgnoreCase("scollega")) {
            // fuori dal thread del gioco: il ponte potrebbe essere impegnato con Discord
            UUID u = p.getUniqueId();
            giro.execute(() -> avvisa(u, ponte.scollega(u) ? "§7Discord scollegato." : "§cNon avevi collegato Discord."));
            return true;
        }
        if (ponte.collegato(p.getUniqueId())) { p.sendMessage(P + "§aSei già collegato. §7Per cambiare account: §f/scollega"); return true; }
        p.sendMessage(P + "§7Il tuo codice è §e§l" + ponte.nuovoCodice(p.getUniqueId()));
        p.sendMessage(P + "§7Scrivilo nel canale §f#collega §7del nostro Discord entro 10 minuti: §b" + link);
        p.sendMessage(P + "§cNon darlo a nessuno.");
        return true;
    }
}
