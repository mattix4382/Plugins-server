package it.sistemaend;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 * /sistemaend: crea di nascosto un End nuovo con lo stesso seed, copia l'isola del drago blocco per blocco
 * in quello vero e poi lo cancella. Non tocca la lotta col drago: niente drago e niente secondo uovo.
 */
public final class SistemaEnd extends org.bukkit.plugin.java.JavaPlugin {
    private static final String P = "§5§lEND §8» §7";
    private static final String COPIA = "sistemaend_temp";
    private static final Set<String> STAFF = Set.of("mattix4382", "_d4nyy_");
    private static final int DA = -14, A = 13; // chunk: circa 224 blocchi dal centro per lato

    private boolean lavora;

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (s instanceof Player p && !STAFF.contains(p.getName().toLowerCase(Locale.ROOT))) { s.sendMessage("§cNon hai il permesso."); return true; }
        if (lavora) { s.sendMessage(P + "§cSto già lavorando, aspetta."); return true; }
        World end = null;
        for (World w : Bukkit.getWorlds()) if (w.getEnvironment() == World.Environment.THE_END && !w.getName().contains(COPIA) && !w.getName().toLowerCase(Locale.ROOT).startsWith("duelli")) { end = w; break; }
        if (end == null) { s.sendMessage(P + "§cNon trovo l'End."); return true; }
        for (Player p : Bukkit.getOnlinePlayers()) {
            Location q = p.getLocation();
            if (p.getWorld() == end && Math.abs(q.getX()) < 260 && Math.abs(q.getZ()) < 260 && p.getGameMode() != GameMode.SPECTATOR) {
                s.sendMessage(P + "§c" + p.getName() + " è sull'isola: §7deve uscire prima, se no resta dentro i blocchi."); return true;
            }
        }
        if (a.length > 0 && a[0].equalsIgnoreCase("annulla")) { annulla(s, end); return true; }
        lavora = true;
        s.sendMessage(P + "Comincio, ci vuole circa un minuto. Non entrare nell'End.");
        try { new Lavoro(s, end).parti(); }
        catch (Exception e) { lavora = false; s.sendMessage(P + "§cErrore: " + e); getLogger().log(java.util.logging.Level.SEVERE, "sistemaend", e); }
        return true;
    }

    /** blocchi che non si toccano mai, anche se nell'isola nuova lì c'è altro */
    static boolean intoccabile(String t) {
        return t.equals("BEDROCK") || t.equals("END_PORTAL") || t.equals("END_GATEWAY") || t.equals("DRAGON_EGG") || contenitore(t);
    }

    static boolean contenitore(String t) {
        return t.endsWith("CHEST") || t.endsWith("SHULKER_BOX") || t.equals("BARREL") || t.equals("HOPPER") || t.equals("DROPPER") || t.equals("DISPENSER")
            || t.equals("CRAFTER") || t.equals("SPAWNER") || t.endsWith("FURNACE") || t.equals("SMOKER") || t.equals("BREWING_STAND") || t.endsWith("SHELF");
    }

    private final class Lavoro {
        final CommandSender s; final World vero, copia; final File salvati; final PrintWriter prima;
        final List<int[]> chunk = new ArrayList<>(); final List<String> tenuti = new ArrayList<>();
        int fatti, cambiati, centro;

        Lavoro(CommandSender s, World vero) throws IOException {
            this.s = s; this.vero = vero;
            for (int x = DA; x <= A; x++) for (int z = DA; z <= A; z++) chunk.add(new int[] {x, z});
            copia = Bukkit.createWorld(new WorldCreator(COPIA).environment(World.Environment.THE_END).seed(vero.getSeed()).generateStructures(false));
            if (copia == null) throw new IOException("non riesco a creare la copia");
            copia.setAutoSave(false);
            getDataFolder().mkdirs();
            salvati = new File(getDataFolder(), "prima-" + System.currentTimeMillis() + ".txt.gz");
            prima = new PrintWriter(new OutputStreamWriter(new GZIPOutputStream(new FileOutputStream(salvati)), StandardCharsets.UTF_8));
        }

        void parti() {
            // il centro serve prima di tutto: l'altezza del portale
            CompletableFuture.allOf(vero.getChunkAtAsync(0, 0, true), copia.getChunkAtAsync(0, 0, true)).whenComplete((v, err) -> Bukkit.getScheduler().runTask(SistemaEnd.this, () -> {
                if (err != null) { fine(err); return; }
                centro = altezzaPortale();
                getLogger().info("Portale a Y " + centro);
                prossimo();
            }));
        }

        /** la colonna di bedrock del portale non si può rompere in survival: la cerco lì */
        int altezzaPortale() {
            for (int y = 40; y < 120; y++) {
                boolean colonna = true;
                for (int i = -1; i <= 3 && colonna; i++) colonna = vero.getBlockAt(0, y + i, 0).getType().name().equals("BEDROCK");
                if (colonna) return y;
            }
            return copia.getHighestBlockAt(0, 0).getY();
        }

        void prossimo() {
            if (fatti >= chunk.size()) { fine(null); return; }
            int[] c = chunk.get(fatti);
            CompletableFuture<Chunk> n = copia.getChunkAtAsync(c[0], c[1], true), o = vero.getChunkAtAsync(c[0], c[1], true);
            CompletableFuture.allOf(n, o).whenComplete((v, err) -> Bukkit.getScheduler().runTask(SistemaEnd.this, () -> {
                try {
                    if (err != null) throw err;
                    copiaChunk(c[0], c[1], n.join().getChunkSnapshot(false, false, false), o.join().getChunkSnapshot(false, false, false));
                } catch (Throwable t) { fine(t); return; }
                if (++fatti % 196 == 0) s.sendMessage(P + "Fatto il " + fatti * 100 / chunk.size() + "%");
                prossimo();
            }));
        }

        void copiaChunk(int cx, int cz, ChunkSnapshot nuovo, ChunkSnapshot vecchio) {
            int alto = Math.min(256, vero.getMaxHeight());
            // dove l'isola non arriva non tocco niente: lì possono esserci farm costruite nel vuoto
            boolean vuoto = true;
            for (int y = 0; y < alto && vuoto; y += 16) vuoto = nuovo.isSectionEmpty(y >> 4);
            if (vuoto) return;
            for (int y = 0; y < alto; y++) {
                if ((y & 15) == 0 && nuovo.isSectionEmpty(y >> 4) && vecchio.isSectionEmpty(y >> 4) && (y > centro + 16 || y + 15 < centro - 1)) { y += 15; continue; }
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                    int bx = cx * 16 + x, bz = cz * 16 + z;
                    // la piattaforma di ossidiana dove si arriva: la rifà il gioco da solo
                    if (bx >= 97 && bx <= 103 && bz >= -3 && bz <= 3 && y >= 47 && y <= 54) continue;
                    BlockData era = vecchio.getBlockData(x, y, z), sara = nuovo.getBlockData(x, y, z);
                    if (Math.abs(bx) <= 4 && Math.abs(bz) <= 4 && y >= centro - 1 && y <= centro + 4) {
                        String f = Fontana.blocco(bx, y - centro, bz);
                        if (f != null) sara = Bukkit.createBlockData(f);
                    }
                    if (era.equals(sara)) continue;
                    String t = era.getMaterial().name();
                    if (intoccabile(t)) { if (contenitore(t)) tenuti.add(t + " a " + bx + " " + y + " " + bz); continue; }
                    prima.println(bx + " " + y + " " + bz + " " + era.getAsString());
                    vero.getBlockAt(bx, y, bz).setBlockData(sara, false);
                    cambiati++;
                }
            }
        }

        void fine(Throwable err) {
            lavora = false;
            prima.close();
            File cartella = copia.getWorldFolder();
            if (!Bukkit.unloadWorld(copia, false)) getLogger().warning("La copia dell'End non si è chiusa, sparisce al riavvio.");
            else if (cartella.getName().equals(COPIA)) Bukkit.getScheduler().runTaskAsynchronously(SistemaEnd.this, () -> cancella(cartella));
            if (err != null) {
                s.sendMessage(P + "§cMi sono fermato: " + err + " §7(rimetti com'era con /sistemaend annulla)");
                getLogger().log(java.util.logging.Level.SEVERE, "sistemaend", err);
                return;
            }
            s.sendMessage(P + "§aIsola rifatta! §7Blocchi cambiati: §f" + cambiati);
            getLogger().info("Isola rifatta, blocchi cambiati: " + cambiati);
            if (!tenuti.isEmpty()) {
                s.sendMessage(P + "§eHo lasciato " + tenuti.size() + " casse o simili, per non perdere la roba dentro:");
                for (int i = 0; i < Math.min(10, tenuti.size()); i++) s.sendMessage("§8- §7" + tenuti.get(i));
                for (String t : tenuti) getLogger().info("Lasciato: " + t);
            }
            s.sendMessage(P + "Se non ti piace: §f/sistemaend annulla");
        }
    }

    private static void cancella(File f) {
        File[] dentro = java.nio.file.Files.isSymbolicLink(f.toPath()) ? null : f.listFiles();
        if (dentro != null) for (File x : dentro) cancella(x);
        f.delete();
    }

    // ---------------- torna indietro ----------------
    private void annulla(CommandSender s, World end) {
        File[] f = getDataFolder().listFiles((d, n) -> n.startsWith("prima-") && n.endsWith(".txt.gz"));
        if (f == null || f.length == 0) { s.sendMessage(P + "§cNon c'è niente da annullare."); return; }
        Arrays.sort(f);
        File ultimo = f[f.length - 1];
        BufferedReader r;
        try { r = new BufferedReader(new InputStreamReader(new GZIPInputStream(new FileInputStream(ultimo)), StandardCharsets.UTF_8)); }
        catch (IOException e) { s.sendMessage(P + "§cErrore: " + e.getMessage()); return; }
        lavora = true;
        s.sendMessage(P + "Rimetto tutto com'era...");
        BukkitTask[] t = new BukkitTask[1];
        t[0] = Bukkit.getScheduler().runTaskTimer(this, () -> {
            String err = null; boolean finito = false;
            try {
                for (int i = 0; i < 4000; i++) {
                    String riga = r.readLine();
                    if (riga == null) { finito = true; break; }
                    String[] p = riga.split(" ", 4);
                    Block b = end.getBlockAt(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
                    if (!intoccabile(b.getType().name()) || !contenitore(b.getType().name()) && !b.getType().name().equals("DRAGON_EGG")) b.setBlockData(Bukkit.createBlockData(p[3]), false);
                }
            } catch (Exception e) { finito = true; err = e.toString(); }
            if (!finito) return;
            t[0].cancel(); lavora = false;
            try { r.close(); } catch (IOException ignored) { }
            if (err != null) { s.sendMessage(P + "§cErrore: " + err); return; }
            ultimo.renameTo(new File(getDataFolder(), "annullato-" + ultimo.getName()));
            s.sendMessage(P + "§aRimesso com'era.");
        }, 1L, 1L);
    }
}
