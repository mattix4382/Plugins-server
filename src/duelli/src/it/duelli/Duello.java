package it.duelli;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class Duello {

    public enum Stato { PREPARAZIONE, COMBATTIMENTO, FINE }

    public final int slot;
    /** squadre: 1v1, 2v2 oppure 2v1. pa/pb = primo giocatore di ogni squadra */
    public final List<Player> teamA, teamB;
    public final Player pa, pb;
    public final UUID a, b;
    /** chi è stato eliminato (resta a guardare finché il duel non finisce) */
    public final Set<UUID> morti = new HashSet<>();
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
    /** posti del pubblico vero (arena romana): x, y, z, direzione, colore */
    public List<double[]> pubblico = List.of();
    /** /train: allenamento da solo con un manichino */
    public boolean allenamento;
    public org.bukkit.entity.Entity manichino;

    public Duello(int slot, List<Player> teamA, List<Player> teamB, Kit kit, double scommessa, World mondo) {
        this.slot = slot; this.teamA = new ArrayList<>(teamA); this.teamB = new ArrayList<>(teamB);
        this.pa = teamA.get(0); this.pb = teamB.get(0);
        this.a = pa.getUniqueId(); this.b = pb.getUniqueId();
        this.kit = kit; this.scommessa = scommessa; this.mondo = mondo;
        this.cx = 1000 * (slot + 1);
    }

    public boolean isA(UUID u) { for (Player p : teamA) if (p.getUniqueId().equals(u)) return true; return false; }
    public boolean isB(UUID u) { for (Player p : teamB) if (p.getUniqueId().equals(u)) return true; return false; }
    public boolean membro(UUID u) { return isA(u) || isB(u); }
    /** true se i due sono in squadre diverse dello stesso duel */
    public boolean nemici(UUID x, UUID y) { return membro(x) && membro(y) && isA(x) != isA(y); }
    public List<Player> squadra(boolean squadraA) { return squadraA ? teamA : teamB; }
    public List<Player> tutti() { List<Player> l = new ArrayList<>(teamA); l.addAll(teamB); return l; }
    public boolean eSquadre() { return teamA.size() > 1 || teamB.size() > 1; }
    public boolean squadraViva(boolean squadraA) {
        for (Player p : squadra(squadraA)) if (p.isOnline() && !morti.contains(p.getUniqueId())) return true;
        return false;
    }
    /** un avversario di u (preferisce uno ancora vivo) */
    public UUID avversario(UUID u) {
        List<Player> altri = squadra(!isA(u));
        for (Player p : altri) if (p.isOnline() && !morti.contains(p.getUniqueId())) return p.getUniqueId();
        return altri.get(0).getUniqueId();
    }
    public Player giocatore(UUID u) {
        for (Player p : teamA) if (p.getUniqueId().equals(u)) return p;
        for (Player p : teamB) if (p.getUniqueId().equals(u)) return p;
        return pa;
    }
    /** nomi di una squadra: "A" oppure "A e B" */
    public String nomi(boolean squadraA) {
        StringBuilder sb = new StringBuilder();
        for (Player p : squadra(squadraA)) { if (sb.length() > 0) sb.append(" e "); sb.append(p.getName()); }
        return sb.toString();
    }

    /** punto di partenza di un giocatore: il compagno di squadra parte un po' di lato */
    public Location spawnPer(Player p) {
        boolean sa = isA(p.getUniqueId());
        Location l = spawn(sa);
        int idx = squadra(sa).indexOf(p);
        if (idx > 0) l.add(idx % 2 == 1 ? 2 : -2, 0, 0);
        return l;
    }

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
