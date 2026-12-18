package it.bantotem;

import java.io.*;
import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class BanTotemPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    private static final String MESSAGGIO = "§cSei stato bannato per 1 giorno";
    private NamespacedKey targetKey;
    private File file;
    private final Properties bannati = new Properties(); // uuid -> scadenza (ms)

    @Override
    public void onEnable() {
        targetKey = new NamespacedKey(this, "bantotem");
        getDataFolder().mkdirs();
        file = new File(getDataFolder(), "bannati.properties");
        if (file.exists()) try (InputStream in = new FileInputStream(file)) { bannati.load(in); } catch (IOException ignored) { }
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    // /bantotem: dà all'admin un Totem del Ban
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player admin)) {
            sender.sendMessage("§cQuesto comando si può usare solo in gioco.");
            return true;
        }
        if (!admin.hasPermission("bantotem.use")) {
            admin.sendMessage("§cNon hai il permesso per usare questo comando.");
            return true;
        }

        ItemStack totem = ItemStack.of(Material.TOTEM_OF_UNDYING);
        ItemMeta meta = totem.getItemMeta();
        meta.setDisplayName("§4§lTotem del Ban");
        String motivo = args.length > 0 ? String.join(" ", args) : "decisione dello staff";
        meta.setLore(List.of(
                "§7Colpisci un giocatore con questo totem",
                "§7per bannarlo per §c1 giorno§7. Si usa una volta sola.",
                "§7Causa: §f" + motivo));
        meta.getPersistentDataContainer().set(targetKey, PersistentDataType.STRING, motivo);
        totem.setItemMeta(meta);

        if (!admin.getInventory().addItem(totem).isEmpty()) {
            admin.sendMessage("§cHai l'inventario pieno! Libera uno spazio e riprova.");
            return true;
        }
        admin.sendMessage("§aHai ricevuto il Totem del Ban (causa: §f" + motivo + "§a). Colpisci il giocatore da bannare.");
        return true;
    }

    // Quando l'admin colpisce il giocatore giusto con il totem in mano, lo banna
    @EventHandler
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player admin)) return;
        if (!(event.getEntity() instanceof Player victim)) return;

        ItemStack held = admin.getInventory().getItemInMainHand();
        if (held == null || held.getType() != Material.TOTEM_OF_UNDYING) return;

        String marker = held.getPersistentDataContainer().get(targetKey, PersistentDataType.STRING);
        if (marker == null) return; // totem normale, non fa niente

        event.setCancelled(true); // nessun danno
        if (!admin.hasPermission("bantotem.use")) {
            admin.sendMessage("§cNon hai il permesso per usare questo totem.");
            return;
        }
        held.setAmount(held.getAmount() - 1); // il totem si consuma
        String motivo = "si".equals(marker) ? "decisione dello staff" : marker;
        victim.ban("Sei stato bannato per 1 giorno. Causa: " + motivo, Duration.ofDays(1), admin.getName(), false);
        bannati.setProperty(victim.getUniqueId().toString(), String.valueOf(System.currentTimeMillis() + Duration.ofDays(1).toMillis()));
        salva();
        victim.kickPlayer(MESSAGGIO);
        admin.sendMessage("§aHai bannato §f" + victim.getName() + " §aper 1 giorno.");
        Bukkit.broadcastMessage("§c§l⚠ §f" + victim.getName() + " §cè stato bannato per 1 giorno. §7Causa: §f" + motivo);
    }

    // Se prova a rientrare mentre è bannato dal totem, vede solo il messaggio semplice
    @EventHandler
    public void onLogin(PlayerLoginEvent event) {
        if (event.getResult() != PlayerLoginEvent.Result.KICK_BANNED) return;
        String id = event.getPlayer().getUniqueId().toString();
        String scade = bannati.getProperty(id);
        if (scade == null) return;
        try {
            if (System.currentTimeMillis() < Long.parseLong(scade)) {
                event.setKickMessage(MESSAGGIO);
                return;
            }
        } catch (NumberFormatException ignored) { }
        bannati.remove(id);
        salva();
    }

    private void salva() {
        try (OutputStream out = new FileOutputStream(file)) { bannati.store(out, "Bannati dal Totem del Ban"); } catch (IOException ignored) { }
    }
}
