package it.comodita;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class ComoditaPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    // 6 chunk = 96 blocchi
    private static final double RAGGIO = 6 * 16;

    private final TpAuto tpAuto = new TpAuto(this);
    private final Set<UUID> noMob = new HashSet<>();
    private final Set<UUID> nightVision = new HashSet<>();

    @Override
    public void onEnable() {
        for (String s : getConfig().getStringList("mobspawn-off")) noMob.add(UUID.fromString(s));
        for (String s : getConfig().getStringList("nightvision")) nightVision.add(UUID.fromString(s));
        Bukkit.getPluginManager().registerEvents(this, this);
        tpAuto.avvia();
        // Ogni 2 secondi rimette la night vision a chi l'ha attiva (dopo morte, latte, ecc.)
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (nightVision.contains(p.getUniqueId()) && !p.hasPotionEffect(PotionEffectType.NIGHT_VISION)) {
                    daiNV(p);
                }
            }
        }, 20L, 40L);
        // Ogni 2 secondi toglie i mostri naturali già presenti vicino a chi ha /mobspawn off
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (noMob.isEmpty()) return;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (noMob.contains(p.getUniqueId())) pulisci(p);
            }
        }, 40L, 40L);
    }

    /** come nascono i mostri che si possono togliere (spawner, uova e comandi restano) */
    private static final Set<String> NATURALI = Set.of(
            "NATURAL", "PATROL", "REINFORCEMENTS", "CHUNK_GEN", "JOCKEY", "MOUNT", "DEFAULT", "LIGHTNING", "SILVERFISH_BLOCK");
    /** mostri speciali che non tolgo mai */
    private static final Set<String> PROTETTI = Set.of(
            "ELDER_GUARDIAN", "SHULKER", "WARDEN", "WITHER", "ENDER_DRAGON", "RAVAGER_BOSS");

    private static void pulisci(Player p) {
        for (org.bukkit.entity.Entity e : p.getNearbyEntities(RAGGIO, RAGGIO, RAGGIO)) {
            if (!(e instanceof Enemy) || !(e instanceof org.bukkit.entity.LivingEntity le)) continue;
            if (!e.isValid() || e.getCustomName() != null || !le.getRemoveWhenFarAway()) continue; // nominati o fissi: restano
            if (PROTETTI.contains(e.getType().name())) continue;
            CreatureSpawnEvent.SpawnReason r = e.getEntitySpawnReason();
            if (r != null && !NATURALI.contains(r.name())) continue; // da spawner/uova/comandi: restano
            e.remove();
        }
    }

    private void salva() {
        getConfig().set("mobspawn-off", noMob.stream().map(UUID::toString).toList());
        getConfig().set("nightvision", nightVision.stream().map(UUID::toString).toList());
        saveConfig();
    }

    private static void daiNV(Player p) {
        // durata infinita, livello massimo, senza particelle
        p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, PotionEffect.INFINITE_DURATION, 255, true, false, true));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("§cSolo in gioco.");
            return true;
        }
        if (command.getName().equalsIgnoreCase("tpauto")) { tpAuto.comando(p, args); return true; }
        UUID id = p.getUniqueId();

        if (command.getName().equalsIgnoreCase("nv")) {
            if (nightVision.remove(id)) {
                p.removePotionEffect(PotionEffectType.NIGHT_VISION);
                p.sendMessage("§cNight vision disattivata.");
            } else {
                nightVision.add(id);
                daiNV(p);
                p.sendMessage("§aNight vision attivata. §7Riscrivi /nv per toglierla.");
            }
            salva();
            return true;
        }

        // /mobspawn on | off
        if (args.length != 1 || !(args[0].equalsIgnoreCase("on") || args[0].equalsIgnoreCase("off"))) {
            p.sendMessage("§eUso: §f/mobspawn off §7(niente mostri vicino a te) §8| §f/mobspawn on §7(mostri normali)");
            p.sendMessage("§7Adesso i mostri vicino a te sono: " + (noMob.contains(id) ? "§cbloccati" : "§anormali"));
            return true;
        }
        if (args[0].equalsIgnoreCase("off")) {
            noMob.add(id);
            p.sendMessage("§aMob disattivati: §7nessun mostro nascerà entro 6 chunk da te, e quelli già vicini spariscono. Gli animali sì.");
        } else {
            noMob.remove(id);
            p.sendMessage("§aMob attivati: §7i mostri nascono di nuovo normalmente vicino a te.");
        }
        salva();
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (noMob.isEmpty()) return;
        if (!(event.getEntity() instanceof Enemy)) return; // animali e villager: sempre ok
        CreatureSpawnEvent.SpawnReason r = event.getSpawnReason();
        if (!NATURALI.contains(r.name())) return; // spawner e uova ok

        Location l = event.getEntity().getLocation();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!noMob.contains(p.getUniqueId())) continue;
            Location pl = p.getLocation();
            if (pl.getWorld() != l.getWorld()) continue;
            double dx = pl.getX() - l.getX(), dz = pl.getZ() - l.getZ();
            if (dx * dx + dz * dz <= RAGGIO * RAGGIO) {
                event.setCancelled(true);
                return;
            }
        }
    }
}
