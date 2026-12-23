package it.comandi;

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerCommandSendEvent;

public final class Comandi extends org.bukkit.plugin.java.JavaPlugin implements Listener {
    @Override
    public void onEnable() { Bukkit.getPluginManager().registerEvents(this, this); }

    private static boolean staff(Player p) {
        return p.isOp() || p.getName().equalsIgnoreCase("Mattix4382") || p.getName().equalsIgnoreCase("_D4NYY_");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTab(AsyncTabCompleteEvent e) {
        if (!(e.getSender() instanceof Player p)) return;
        boolean st = staff(p);
        List<String> nomi = new ArrayList<>();
        // chi e' in vanish non compare agli altri
        for (Player o : Bukkit.getOnlinePlayers()) if (o != p && (st || !o.hasMetadata("vanished"))) nomi.add(o.getName());
        List<String> r = Regole.suggerisci(e.getBuffer(), st, nomi);
        if (r == null) return;
        e.setCompletions(new ArrayList<>(r));
        e.setHandled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLista(PlayerCommandSendEvent e) {
        if (staff(e.getPlayer())) return;
        Set<String> tutti = new HashSet<>(e.getCommands());
        e.getCommands().removeIf(c -> Regole.daNascondere(c, tutti));
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p) || !staff(p)) { s.sendMessage("§cNon hai il permesso."); return true; }
        p.performCommand("suspect");
        return true;
    }
}
