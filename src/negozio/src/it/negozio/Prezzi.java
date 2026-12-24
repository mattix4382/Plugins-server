package it.negozio;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;

import java.util.*;

/**
 * Prezzi di vendita automatici.
 * - Oggetti craftati: valgono il 40% in piu dei materiali grezzi con cui si fanno (valore di vendita).
 *   Ricette "avanti e indietro" (blocco <-> lingotti) non contano, cosi non si fanno soldi infiniti.
 *   Non valgono mai piu del 95% di quanto costerebbe comprarli (o comprare i materiali) nel negozio.
 * - Ogni altro oggetto senza prezzo vale almeno 5$.
 */
final class Prezzi {
    static final double GUADAGNO_CRAFT = 1.40;
    static final double MINIMO = 5;
    private static final Set<String> MAI = new HashSet<>(Arrays.asList(
        "bedrock", "barrier", "command_block", "chain_command_block", "repeating_command_block", "command_block_minecart",
        "structure_block", "structure_void", "jigsaw", "light", "debug_stick", "spawner", "trial_spawner", "vault",
        "end_portal_frame", "reinforced_deepslate", "budding_amethyst", "knowledge_book", "petrified_oak_slab", "test_block", "test_instance_block"));

    private final NegozioPlugin plugin;
    private final Map<Material, List<Recipe>> ricette = new HashMap<>();
    private final Map<Material, Double> grezzo = new HashMap<>();
    private final Set<Material> inCorso = new HashSet<>();

    Prezzi(NegozioPlugin plugin) { this.plugin = plugin; }

    Map<Material, Double> calcola() {
        Map<Material, Double> out = new HashMap<>();
        try {
            Iterator<Recipe> it = Bukkit.recipeIterator();
            while (it.hasNext()) {
                Recipe r = it.next();
                if (!(r instanceof ShapedRecipe) && !(r instanceof ShapelessRecipe)) continue;
                if (r.getResult() == null || r.getResult().getType().isAir()) continue;
                ricette.computeIfAbsent(r.getResult().getType(), k -> new ArrayList<>()).add(r);
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("Ricette non lette: " + t);
        }
        // tolgo le ricette "avanti e indietro"
        for (Map.Entry<Material, List<Recipe>> e : ricette.entrySet()) {
            Material res = e.getKey();
            e.getValue().removeIf(r -> { for (Material ing : ingredienti(r)) if (usa(ing, res)) return true; return false; });
        }
        int craft = 0, minimi = 0;
        for (Material m : Material.values()) {
            String n = m.name().toLowerCase(Locale.ROOT);
            if (n.startsWith("legacy_") || MAI.contains(n) || n.endsWith("_spawn_egg")) continue;
            try { if (!m.isItem() || m.isAir()) continue; } catch (Throwable t) { continue; }
            if (plugin.vendiConfig(m) > 0) continue; // deciso nel config
            double v = -1;
            List<Recipe> rs = ricette.get(m);
            if (rs != null && !rs.isEmpty()) {
                double g = grezzo(m);
                if (g > 0) {
                    v = g * GUADAGNO_CRAFT;
                    double tetto = tettoNegozio(m);
                    if (tetto > 0 && v > tetto) v = tetto;
                    craft++;
                }
            }
            if (v <= 0) {
                Double f = plugin.prezziFile().get(m);
                if (f != null && f > 0) v = f;
            }
            if (v <= 0) { v = MINIMO; minimi++; }
            double compra = plugin.compraNegozio(m);
            if (compra > 0 && v > compra * 0.95) v = compra * 0.95; // mai piu di quanto costa nel negozio
            out.put(m, Math.round(v * 100) / 100.0);
        }
        plugin.getLogger().info("Prezzi automatici: " + craft + " oggetti craftati (+40%), " + minimi + " oggetti al minimo.");
        return out;
    }

    private boolean usa(Material ing, Material res) {
        List<Recipe> rs = ricette.get(ing);
        if (rs == null) return false;
        for (Recipe r : rs) if (ingredienti(r).contains(res)) return true;
        return false;
    }

    /** valore dei materiali grezzi per 1 pezzo (senza il 40%) */
    private double grezzo(Material m) {
        Double g = grezzo.get(m);
        if (g != null) return g;
        double fisso = plugin.vendiConfig(m);
        if (fisso > 0) return fisso;
        List<Recipe> rs = ricette.get(m);
        if (rs == null || rs.isEmpty() || inCorso.contains(m)) {
            Double f = plugin.prezziFile().get(m);
            return f == null ? -1 : f;
        }
        inCorso.add(m);
        double best = -1;
        for (Recipe r : rs) {
            double tot = 0; boolean ok = true;
            for (List<Material> scelta : slot(r)) {
                double min = -1;
                for (Material c : scelta) { double x = grezzo(c); if (x > 0 && (min < 0 || x < min)) min = x; }
                if (min < 0) { ok = false; break; }
                tot += min;
            }
            if (!ok) continue;
            int q = Math.max(1, r.getResult().getAmount());
            double v = tot / q;
            if (best < 0 || v < best) best = v;
        }
        inCorso.remove(m);
        grezzo.put(m, best);
        return best;
    }

    /** quanto costerebbe comprare nel negozio i materiali della ricetta piu economica (-1 se non si puo) */
    private double tettoNegozio(Material m) {
        double best = -1;
        for (Recipe r : ricette.getOrDefault(m, List.of())) {
            double tot = 0; boolean ok = true;
            for (List<Material> scelta : slot(r)) {
                double min = -1;
                for (Material c : scelta) { double x = plugin.compraNegozio(c); if (x > 0 && (min < 0 || x < min)) min = x; }
                if (min < 0) { ok = false; break; }
                tot += min;
            }
            if (!ok) continue;
            double v = tot / Math.max(1, r.getResult().getAmount()) * 0.95;
            if (best < 0 || v < best) best = v;
        }
        return best;
    }

    static List<List<Material>> slot(Recipe r) {
        List<List<Material>> out = new ArrayList<>();
        if (r instanceof ShapedRecipe sr) {
            Map<Character, RecipeChoice> mp = sr.getChoiceMap();
            for (String riga : sr.getShape()) for (char c : riga.toCharArray()) {
                RecipeChoice ch = mp.get(c);
                List<Material> l = scelte(ch);
                if (l != null) out.add(l);
            }
        } else if (r instanceof ShapelessRecipe sl) {
            for (RecipeChoice ch : sl.getChoiceList()) { List<Material> l = scelte(ch); if (l != null) out.add(l); }
        }
        return out;
    }

    /** tagliapietre, fornace e tintura: ingressi letti per nome perche cambiano da versione a versione */
    static List<List<Material>> slotLavorati(Recipe r) {
        List<List<Material>> out = new ArrayList<>();
        for (String g : new String[] {"getInputChoice", "getInput", "getMaterial"}) try {
            Object ch = r.getClass().getMethod(g).invoke(r);
            if (ch instanceof RecipeChoice c && scelte(c) != null) {
                out.add(scelte(c));
                if (g.equals("getInputChoice")) break;
            }
        } catch (ReflectiveOperationException ignored) { }
        return out;
    }

    private static List<Material> scelte(RecipeChoice ch) {
        if (ch == null) return null;
        if (ch instanceof RecipeChoice.MaterialChoice mc) return mc.getChoices();
        if (ch instanceof RecipeChoice.ExactChoice ec) {
            List<Material> l = new ArrayList<>();
            for (org.bukkit.inventory.ItemStack i : ec.getChoices()) l.add(i.getType());
            return l;
        }
        return null;
    }

    private static Set<Material> ingredienti(Recipe r) {
        Set<Material> s = new HashSet<>();
        for (List<Material> l : slot(r)) s.addAll(l);
        return s;
    }
}
