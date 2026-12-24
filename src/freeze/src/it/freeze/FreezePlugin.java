package it.freeze;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class FreezePlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    private final Set<UUID> frozen = new HashSet<>();

    @Override
    public void onEnable() {
        carica();
        Bukkit.getPluginManager().registerEvents(this, this);
        // Ogni 5 secondi ricorda al giocatore bloccato cosa sta succedendo
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (frozen.contains(p.getUniqueId())) {
                    p.sendMessage("§c§lSei bloccato da un admin. §7Non uscire dal server e aspetta istruzioni.");
                }
            }
        }, 100L, 100L);
    }

    // I bloccati restano bloccati anche dopo un riavvio
    private java.io.File file() { return new java.io.File(getDataFolder(), "bloccati.txt"); }

    private void carica() {
        if (!file().exists()) return;
        try { for (String r : java.nio.file.Files.readAllLines(file().toPath())) if (!r.isBlank()) frozen.add(UUID.fromString(r.trim())); }
        catch (Exception e) { getLogger().warning("bloccati.txt: " + e); }
    }

    private void salva() {
        StringBuilder b = new StringBuilder();
        for (UUID u : frozen) b.append(u).append('\n');
        try { getDataFolder().mkdirs(); java.nio.file.Files.writeString(file().toPath(), b.toString()); }
        catch (Exception e) { getLogger().warning("bloccati.txt: " + e); }
    }

    private boolean isFrozen(Player p) {
        return frozen.contains(p.getUniqueId());
    }

    // /freeze <giocatore>: blocca o sblocca
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("freeze.use")) {
            sender.sendMessage("§cNon hai il permesso per usare questo comando.");
            return true;
        }
        boolean soloSblocca = command.getName().equalsIgnoreCase("unfreeze");
        if (args.length != 1) {
            sender.sendMessage(soloSblocca ? "§eUso: /unfreeze <giocatore>" : "§eUso: /freeze <giocatore>  §7(per sbloccare: /unfreeze <giocatore>)");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage("§cIl giocatore §f" + args[0] + " §cnon è online.");
            return true;
        }
        if (soloSblocca) {
            if (frozen.remove(target.getUniqueId())) {
                salva();
                target.sendMessage("§aSei stato sbloccato. Puoi muoverti di nuovo.");
                sender.sendMessage("§aHai sbloccato §f" + target.getName() + "§a.");
            } else {
                sender.sendMessage("§e" + target.getName() + " §enon è bloccato.");
            }
            return true;
        }
        if (target == sender) {
            sender.sendMessage("§cNon puoi bloccare te stesso.");
            return true;
        }

        if (frozen.remove(target.getUniqueId())) {
                salva();
            target.sendMessage("§aSei stato sbloccato. Puoi muoverti di nuovo.");
            sender.sendMessage("§aHai sbloccato §f" + target.getName() + "§a.");
        } else {
            frozen.add(target.getUniqueId());
            salva();
            target.sendMessage("§c§lSei stato bloccato da un admin!");
            target.sendMessage("§7Non puoi muoverti. Non uscire dal server e aspetta istruzioni.");
            sender.sendMessage("§aHai bloccato §f" + target.getName() + "§a. Per sbloccarlo: §f/unfreeze "
                    + target.getName());
        }
        return true;
    }

    // Non può camminare, saltare o volare (può solo girare la testa)
    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (!isFrozen(event.getPlayer())) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) return;
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    // Non può usare comandi (così non scappa con /home, /spawn, /tpa...)
    @EventHandler
    public void onCommandUse(PlayerCommandPreprocessEvent event) {
        if (isFrozen(event.getPlayer())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§cSei bloccato: non puoi usare comandi.");
        }
    }

    // Non può colpire nessuno e nessuno può colpire lui
    @EventHandler
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p && isFrozen(p)) event.setCancelled(true);
        if (event.getEntity() instanceof Player p && isFrozen(p)) event.setCancelled(true);
    }

    // Se esce dal server mentre è bloccato, gli admin vengono avvisati
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        if (!isFrozen(p)) return;
        for (Player admin : Bukkit.getOnlinePlayers()) {
            if (admin.hasPermission("freeze.use")) {
                admin.sendMessage("§c§l[Freeze] §f" + p.getName() + " §cè uscito dal server mentre era bloccato!");
            }
        }
    }

    // Se rientra, è ancora bloccato
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (isFrozen(p)) {
            p.sendMessage("§c§lSei ancora bloccato da un admin. §7Aspetta istruzioni.");
            for (Player admin : Bukkit.getOnlinePlayers()) {
                if (admin != p && admin.hasPermission("freeze.use")) {
                    admin.sendMessage("§e[Freeze] §f" + p.getName() + " §eè rientrato ed è ancora bloccato.");
                }
            }
        }
    }
}
