package it.missioni;

import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.entity.EntityType;

import java.util.*;

/** Una delle 100 missioni, letta da missioni.txt dentro il plugin. */
final class Missione {
    enum Tipo { MOB, RACCOLTO, ROMPI, PESCA, GIOCA, STAT, CREA, CUOCI, DUELLO, PVP, VENDI }

    static final Set<String> PIETRA = new HashSet<>(Arrays.asList("stone", "deepslate", "andesite", "diorite", "granite", "tuff", "calcite", "blackstone", "basalt", "cobblestone", "cobbled_deepslate"));

    final char livello;
    final Tipo tipo;
    final String testo, icona, id;
    final Set<String> cosa = new LinkedHashSet<>();
    final List<Material> materiali = new ArrayList<>();
    final List<Statistic> statistiche = new ArrayList<>();
    final long quanti;     // nell'unita vera (centimetri per le distanze, secondi per il tempo)
    final int diviso;      // per mostrarla: 100 = blocchi, 60 = minuti
    final double premio;

    private Missione(String[] c) {
        livello = c[0].charAt(0); tipo = Tipo.valueOf(c[1]);
        for (String s : c[2].split(",")) if (!s.isEmpty()) cosa.add(s);
        diviso = tipo == Tipo.GIOCA ? 60 : c[2].endsWith("_CM") ? 100 : 1;
        quanti = Long.parseLong(c[3]) * diviso;
        premio = Double.parseDouble(c[4]) * 1000;
        icona = c[5]; testo = c[6];
        id = (livello + "_" + tipo + "_" + c[2].replaceAll("[^A-Za-z_]", "-") + "_" + c[3]);
    }

    /** null (e un motivo nel log) se questa versione del gioco non ha quello che serve */
    static Missione leggi(String riga, java.util.logging.Logger log) {
        try {
            Missione m = new Missione(riga.split("\\|", -1));
            switch (m.tipo) {
                case CREA, CUOCI -> {
                    for (String s : m.cosa) { Material x = Material.matchMaterial(s); if (x != null) m.materiali.add(x); }
                    if (m.materiali.isEmpty()) throw new IllegalArgumentException("oggetto sconosciuto");
                }
                case STAT -> { for (String s : m.cosa) m.statistiche.add(Statistic.valueOf(s)); }
                case MOB -> {
                    boolean uno = m.cosa.contains("OSTILI");
                    for (String s : m.cosa) if (!uno) try { EntityType.valueOf(s.toUpperCase(Locale.ROOT)); uno = true; } catch (IllegalArgumentException ignored) { }
                    if (!uno) throw new IllegalArgumentException("mob sconosciuto");
                }
                default -> { }
            }
            return m;
        } catch (Throwable t) {
            log.warning("Missione saltata (" + riga + "): " + t.getMessage());
            return null;
        }
    }

    boolean vale(String nome) {
        if (cosa.contains(nome) || cosa.contains("TUTTI") || cosa.contains("TUTTO")) return true;
        if (cosa.contains("PIETRA")) return PIETRA.contains(nome);
        if (cosa.contains("TRONCHI")) return !nome.startsWith("stripped_") && (nome.endsWith("_log") || nome.endsWith("_wood") || nome.equals("crimson_stem") || nome.equals("warped_stem") || nome.endsWith("_hyphae"));
        return false;
    }

    String nomeLivello() { return livello == 'F' ? "§aFacile" : livello == 'M' ? "§eMedia" : "§cDifficile"; }
    String colore() { return livello == 'F' ? "§a" : livello == 'M' ? "§e" : "§c"; }

    /** righe di aiuto nel menu */
    String nota() {
        return switch (tipo) {
            case ROMPI -> cosa.iterator().next().endsWith("_ore") ? "Con Tocco di velluto non vale" : "I blocchi messi da un giocatore non valgono";
            case VENDI -> "Vale con /sell, sell axe e spawner";
            case PVP -> "Fuori dai duel, ogni giocatore vale 1 volta";
            case DUELLO -> "Ogni avversario vale 1 volta";
            case RACCOLTO -> "Solo piante cresciute del tutto";
            case CUOCI -> "Devi toglierli tu dalla fornace";
            default -> null;
        };
    }
}
