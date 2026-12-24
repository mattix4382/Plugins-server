package it.duelli;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/** Salva su file l'inventario e lo stato del giocatore prima del duel, così non si perde mai niente. */
public class Salvataggio {

    private final File cartella;

    public Salvataggio(File cartellaPlugin) {
        this.cartella = new File(cartellaPlugin, "salvataggi");
        if (!cartella.exists()) cartella.mkdirs();
    }

    private File file(UUID u) { return new File(cartella, u.toString() + ".yml"); }

    public boolean esiste(UUID u) { return file(u).exists(); }

    public boolean salva(Player p) {
        try {
            YamlConfiguration y = new YamlConfiguration();
            y.set("nome", p.getName());
            y.set("posizione", p.getLocation());
            List<String> oggetti = new ArrayList<>();
            ItemStack[] cont = p.getInventory().getContents();
            for (ItemStack i : cont) {
                if (i == null || i.isEmpty()) { oggetti.add(""); continue; }
                oggetti.add(Base64.getEncoder().encodeToString(i.serializeAsBytes()));
            }
            y.set("inventario", oggetti);
            y.set("vita", p.getHealth());
            y.set("fame", p.getFoodLevel());
            y.set("saturazione", (double) p.getSaturation());
            y.set("livello", p.getLevel());
            y.set("esperienza", (double) p.getExp());
            y.set("modalita", p.getGameMode().name());
            y.set("volo", p.getAllowFlight());
            y.set("effetti", new ArrayList<>(p.getActivePotionEffects()));
            File tmp = new File(file(u(p)).getPath() + ".tmp");
            y.save(tmp);
            java.nio.file.Files.move(tmp.toPath(), file(u(p)).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static UUID u(Player p) { return p.getUniqueId(); }

    public Location posizione(UUID u) {
        File f = file(u);
        if (!f.exists()) return null;
        try { return YamlConfiguration.loadConfiguration(f).getLocation("posizione"); } catch (Throwable t) { return null; }
    }

    /** Ridà tutto al giocatore. Ritorna la posizione dove rimandarlo (o null se non c'era un salvataggio). */
    public Location ripristina(Player p) {
        File f = file(u(p));
        if (!f.exists()) return null;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        if (!y.contains("inventario")) { // file rovinato: lo tengo da parte invece di svuotare tutto
            f.renameTo(new File(cartella, u(p) + "-rovinato-" + System.currentTimeMillis() + ".yml"));
            p.getInventory().clear(); // quello che ha addosso e' il kit del duel
            return null;
        }

        // pulizia
        p.getInventory().clear();
        for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(e.getType());
        p.setFireTicks(0);
        p.setFallDistance(0);

        // inventario
        List<String> oggetti = y.getStringList("inventario");
        ItemStack[] cont = new ItemStack[p.getInventory().getContents().length];
        for (int i = 0; i < oggetti.size() && i < cont.length; i++) {
            String s = oggetti.get(i);
            if (s == null || s.isEmpty()) continue;
            try { cont[i] = ItemStack.deserializeBytes(Base64.getDecoder().decode(s)); } catch (Throwable ignored) { }
        }
        p.getInventory().setContents(cont);

        try { p.setGameMode(GameMode.valueOf(y.getString("modalita"))); } catch (Throwable ignored) { }
        try { p.setHealth(Math.max(1.0, Math.min(20.0, y.getDouble("vita")))); } catch (Throwable ignored) { }
        p.setFoodLevel(y.getInt("fame"));
        p.setSaturation((float) y.getDouble("saturazione"));
        p.setLevel(y.getInt("livello"));
        p.setExp((float) y.getDouble("esperienza"));
        boolean volo = y.getBoolean("volo");
        p.setAllowFlight(volo);
        List<?> eff = y.getList("effetti");
        if (eff != null) for (Object o : eff) if (o instanceof PotionEffect pe) p.addPotionEffect(pe);
        p.updateInventory();

        Location loc = null;
        try { loc = y.getLocation("posizione"); } catch (Throwable ignored) { }
        // prima il gioco salva il giocatore con le sue cose, poi butto la copia: se il server crasha adesso non si perde niente
        try { p.saveData(); } catch (Throwable ignored) { }
        f.delete();
        return loc;
    }
}
