package it.duelli;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class Duello {

    public enum Stato { PREPARAZIONE, COMBATTIMENTO, FINE }

    public final int slot;
    public final Player pa, pb;
    public final UUID a, b;
    public final Kit kit;
    public final double scommessa;
    public final World mondo;
    public final int cx;          // centro X dell'arena
    public final int y = 100;     // altezza del pavimento
    public Stato stato = Stato.PREPARAZIONE;
    public int colpiA, colpiB;
    /** punti a The Bridge e secondi del conto alla rovescia */
    public int puntiA, puntiB, conto = 3;
    public boolean lettoA = true, lettoB = true;
    public int secondi;
    public BukkitTask task;
    public final Set<String> piazzati = new HashSet<>();

    public Duello(int slot, Player pa, Player pb, Kit kit, double scommessa, World mondo) {
        this.slot = slot; this.pa = pa; this.pb = pb;
        this.a = pa.getUniqueId(); this.b = pb.getUniqueId();
        this.kit = kit; this.scommessa = scommessa; this.mondo = mondo;
        this.cx = 1000 * (slot + 1);
    }

    public boolean isA(UUID u) { return a.equals(u); }
    public UUID avversario(UUID u) { return a.equals(u) ? b : a; }
    public Player giocatore(UUID u) { return a.equals(u) ? pa : pb; }

    public int raggioBordo() { return kit.raggio; }

    /** Punti di partenza, li decide Arena quando costruisce la mappa. */
    public Location spawnA, spawnB;
    public static final int LETTO_Z = 30;

    public Location spawn(boolean squadraA) {
        Location l = squadraA ? spawnA : spawnB;
        if (l != null) return l.clone();
        double z = squadraA ? -kit.distanza + 0.5 : kit.distanza + 0.5;
        return new Location(mondo, cx + 0.5, y + 1, z, squadraA ? 0f : 180f, 0f);
    }

    public Location centro() { return new Location(mondo, cx + 0.5, y + 1, 0.5); }

    public static String chiave(Block b) { return b.getX() + "," + b.getY() + "," + b.getZ(); }

    /** 0 = non è un letto del duel, 1 = letto di A, 2 = letto di B */
    public int lettoDi(Block blocco) {
        if (!kit.bedwars()) return 0;
        if (blocco.getX() != cx || blocco.getY() != y + 1) return 0;
        int z = blocco.getZ();
        if (z == -LETTO_Z || z == -LETTO_Z - 1) return 1;
        if (z == LETTO_Z || z == LETTO_Z + 1) return 2;
        return 0;
    }

    public boolean dentroBordo(Location l) {
        double meta = raggioBordo() + 0.5;
        return Math.abs(l.getX() - (cx + 0.5)) <= meta && Math.abs(l.getZ() - 0.5) <= meta;
    }
}
