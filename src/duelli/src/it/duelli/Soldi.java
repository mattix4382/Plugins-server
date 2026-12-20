package it.duelli;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Collegamento a Vault per le scommesse. */
public class Soldi {

    private Economy eco;

    private Economy eco() {
        if (eco == null) {
            try {
                RegisteredServiceProvider<Economy> r = Bukkit.getServicesManager().getRegistration(Economy.class);
                if (r != null) eco = r.getProvider();
            } catch (Throwable ignored) { }
        }
        return eco;
    }

    public boolean attivo() { return eco() != null; }

    public boolean ha(OfflinePlayer p, double q) {
        Economy e = eco();
        return e != null && e.has(p, q);
    }

    public boolean preleva(OfflinePlayer p, double q) {
        Economy e = eco();
        if (e == null) return false;
        try { return e.withdrawPlayer(p, q).transactionSuccess(); } catch (Throwable t) { return false; }
    }

    public void deposita(OfflinePlayer p, double q) {
        Economy e = eco();
        if (e == null || q <= 0) return;
        try { e.depositPlayer(p, q); } catch (Throwable ignored) { }
    }

    /** soldi corti: 1.5k, 2.3m, 1b */
    public static String formato(double v) {
        double a = Math.abs(v);
        String s;
        if (a >= 999_995_000) s = corto(v / 1e9) + "b";
        else if (a >= 999_995) s = corto(v / 1e6) + "m";
        else if (a >= 1000) s = corto(v / 1e3) + "k";
        else s = corto(v);
        return s + "$";
    }
    private static String corto(double x) {
        String s = String.format(Locale.ROOT, "%.2f", x);
        if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    /** Legge "500", "10k", "1.5m". Ritorna -1 se non valido. */
    public static double leggi(String s) {
        try {
            s = s.toLowerCase(Locale.ROOT).replace(",", ".").replace("$", "").trim();
            double molt = 1;
            if (s.endsWith("k")) { molt = 1_000; s = s.substring(0, s.length() - 1); }
            else if (s.endsWith("m")) { molt = 1_000_000; s = s.substring(0, s.length() - 1); }
            else if (s.endsWith("b")) { molt = 1_000_000_000; s = s.substring(0, s.length() - 1); }
            double v = Double.parseDouble(s) * molt;
            if (Double.isNaN(v) || Double.isInfinite(v) || v < 0 || v > 1e13) return -1;
            return Math.floor(v * 100) / 100.0;
        } catch (Throwable t) {
            return -1;
        }
    }
}
