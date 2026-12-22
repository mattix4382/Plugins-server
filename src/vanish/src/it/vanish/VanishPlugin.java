package it.vanish;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.metadata.FixedMetadataValue;

public final class VanishPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    private static final String VEDE = "vanish.see";
    private final Set<UUID> invisibili = new HashSet<>();

    @Override
    public void onEnable() {
        // Chi era in vanish prima del riavvio resta in vanish
        if (getConfig().getConfigurationSection("vanish") != null) {
            for (String id : getConfig().getConfigurationSection("vanish").getKeys(false)) {
                try { invisibili.add(UUID.fromString(id)); } catch (IllegalArgumentException ignored) { }
            }
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (invisibili.contains(p.getUniqueId())) nascondi(p);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("§cSolo in gioco.");
            return true;
        }
        if (!p.hasPermission("vanish.use")) {
            p.sendMessage("§cNon hai il permesso.");
            return true;
        }
        if (invisibili.contains(p.getUniqueId())) esci(p); else entra(p);
        return true;
    }

    private void entra(Player p) {
        String path = "vanish." + p.getUniqueId();
        getConfig().set(path + ".modalita", p.getGameMode().name());
        getConfig().set(path + ".posizione", p.getLocation());
        saveConfig();
        invisibili.add(p.getUniqueId());
        nascondi(p);
        annuncia(p, false);
        p.sendMessage("§a§lVANISH ON §7- sei invisibile e in spettatore. Riscrivi §f/vanish §7per tornare.");
    }

    private void esci(Player p) {
        String path = "vanish." + p.getUniqueId();
        GameMode gm = GameMode.SURVIVAL;
        String salvata = getConfig().getString(path + ".modalita");
        if (salvata != null) {
            try { gm = GameMode.valueOf(salvata); } catch (IllegalArgumentException ignored) { }
        }
        Location dove = getConfig().getLocation(path + ".posizione");
        invisibili.remove(p.getUniqueId());
        getConfig().set(path, null);
        saveConfig();

        if (dove != null) p.teleport(dove); // torna dove era, così non resta dentro un blocco
        p.setGameMode(gm);
        p.removeMetadata("vanished", this);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o != p) o.showPlayer(this, p);
        }
        annuncia(p, true);
        p.sendMessage("§c§lVANISH OFF §7- sei di nuovo visibile.");
    }

    // Nasconde p a tutti quelli che non sono staff e lo mette in spettatore
    private void nascondi(Player p) {
        p.setGameMode(GameMode.SPECTATOR);
        p.setMetadata("vanished", new FixedMetadataValue(this, true));
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o != p && !o.hasPermission(VEDE)) o.hidePlayer(this, p);
        }
    }

    // Messaggio finto di uscita/entrata per i giocatori normali, avviso vero per lo staff
    private void annuncia(Player p, boolean entrato) {
        Component finto = Component.translatable(
                entrato ? "multiplayer.player.joined" : "multiplayer.player.left",
                NamedTextColor.YELLOW, Component.text(p.getName()));
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o == p) continue;
            if (o.hasPermission(VEDE)) {
                o.sendMessage("§7[Vanish] §f" + p.getName() + (entrato ? " §7è tornato visibile." : " §7è andato in vanish."));
            } else {
                o.sendMessage(finto);
            }
        }
    }

    private static final Set<String> TP = Set.of("tp", "teleport", "tele", "tp2p", "tpo", "tphere", "s", "tpohere", "tppos", "tpall",
            "etp", "eteleport", "etele", "etp2p", "etpo", "etphere", "etpohere", "etppos", "etpall");

    // Lo staff si teletrasporta solo in vanish. /tpa e simili restano normali.
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTp(PlayerCommandPreprocessEvent event) {
        Player p = event.getPlayer();
        if (invisibili.contains(p.getUniqueId())) return;
        String[] parole = event.getMessage().substring(1).trim().toLowerCase(java.util.Locale.ROOT).split("\\s+");
        String c = nudo(parole[0]);
        boolean tp = TP.contains(c);
        if (c.equals("execute")) for (int i = 1; i < parole.length - 1; i++)
            if (parole[i].equals("run") && TP.contains(nudo(parole[i + 1]))) tp = true;
        if (!tp) return;
        if (!p.isOp() && !p.hasPermission("vanish.use") && !p.hasPermission("essentials.tp") && !p.hasPermission("minecraft.command.teleport")) return;
        event.setCancelled(true);
        p.sendMessage("§cPuoi usare §f/" + c + " §csolo in vanish. Scrivi prima §f/vanish§c.");
    }

    private static String nudo(String c) { return c.substring(c.indexOf(':') + 1); }

    // /vanish e /v usano sempre questo plugin, non quello di Essentials
    @EventHandler(priority = EventPriority.LOWEST)
    public void onComando(PlayerCommandPreprocessEvent event) {
        String msg = event.getMessage();
        String low = msg.toLowerCase();
        for (String c : new String[] {"/vanish", "/v", "/essentials:vanish", "/essentials:v", "/evanish", "/ev"}) {
            if (low.equals(c) || low.startsWith(c + " ")) {
                event.setMessage("/vanish:vanish" + msg.substring(c.length()));
                return;
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player j = event.getPlayer();
        // Chi entra non deve vedere quelli in vanish
        if (!j.hasPermission(VEDE)) {
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (o != j && invisibili.contains(o.getUniqueId())) j.hidePlayer(this, o);
            }
        }
        // Un admin in vanish rientra senza messaggio
        if (invisibili.contains(j.getUniqueId())) {
            event.joinMessage(null);
            nascondi(j);
            j.sendMessage("§a§lVANISH §7- sei ancora invisibile. Scrivi §f/vanish §7per tornare visibile.");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (invisibili.contains(event.getPlayer().getUniqueId())) event.quitMessage(null);
    }
}
