package it.poptotem;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/**
 * /poptotem <giocatore>: fa scoppiare il totem che ha in mano (danno finto mortale),
 * poi guarda ogni tick quando torna un totem in mano sinistra.
 * Rimesso in 0-3 tick (meno di 0,15 s) senza aprire l'inventario = quasi sicuro auto totem.
 * Alla fine gli ridà il totem consumato.
 */
public final class PopTotemPlugin extends JavaPlugin implements Listener {

    private static final Set<String> STAFF = new HashSet<>(Arrays.asList("mattix4382", "_d4nyy_"));
    private final Set<UUID> inventarioAperto = new HashSet<>();
    private final Set<UUID> inProva = new HashSet<>();

    @Override
    public void onEnable() { Bukkit.getPluginManager().registerEvents(this, this); }

    @EventHandler
    public void onApri(InventoryOpenEvent e) {
        if (inProva.contains(e.getPlayer().getUniqueId())) inventarioAperto.add(e.getPlayer().getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (s instanceof Player p && !STAFF.contains(p.getName().toLowerCase(Locale.ROOT)) && !p.isOp()) {
            s.sendMessage("§cNon hai il permesso."); return true;
        }
        if (a.length < 1) { s.sendMessage("§eUso: /poptotem <giocatore>"); return true; }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null) { s.sendMessage("§cGiocatore non online."); return true; }
        if (inProva.contains(t.getUniqueId())) { s.sendMessage("§cProva già in corso."); return true; }
        PlayerInventory inv = t.getInventory();
        boolean sinistra = totem(inv.getItemInOffHand()), destra = totem(inv.getItemInMainHand());
        if (!sinistra && !destra) { s.sendMessage("§c" + t.getName() + " non ha un totem in mano: prova annullata (non lo uccido)."); return true; }
        int totemPrima = conta(inv);

        UUID id = t.getUniqueId();
        inProva.add(id); inventarioAperto.remove(id);
        try { t.closeInventory(); } catch (Throwable ignored) { }
        t.setNoDamageTicks(0);
        t.damage(10000.0);           // il totem lo salva
        if (t.isDead()) { inProva.remove(id); s.sendMessage("§cIl totem non ha funzionato (è morto)."); return true; }

        final int[] tick = {0};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(this, () -> {
            tick[0]++;
            boolean online = t.isOnline();
            boolean rimesso = online && totem(t.getInventory().getItemInOffHand());
            if (rimesso || tick[0] >= 40 || !online) {
                task[0].cancel();
                inProva.remove(id);
                boolean apriva = inventarioAperto.remove(id);
                String esito;
                if (!online) esito = "§7è uscito durante la prova.";
                else if (!rimesso) esito = "§anon ha rimesso il totem in 2 secondi §7(normale).";
                else {
                    double sec = tick[0] / 20.0;
                    String tempo = "§f" + tick[0] + " tick (" + String.format(Locale.ROOT, "%.2f", sec) + " s)";
                    if (tick[0] <= 3 && !apriva) esito = "§c§lQUASI SICURO AUTO TOTEM §7- rimesso in " + tempo + " §7senza aprire l'inventario";
                    else if (tick[0] <= 6) esito = "§6sospetto §7- rimesso in " + tempo + (apriva ? " §7(ha aperto l'inventario)" : "");
                    else esito = "§anormale §7- rimesso in " + tempo;
                }
                s.sendMessage("§e[PopTotem] §f" + t.getName() + ": " + esito);
                getLogger().info("PopTotem " + t.getName() + " -> " + esito.replaceAll("§.", ""));
                // ridò il totem consumato
                if (online && conta(t.getInventory()) < totemPrima) {
                    Map<Integer, ItemStack> resto = t.getInventory().addItem(ItemStack.of(Material.TOTEM_OF_UNDYING, 1));
                    for (ItemStack r : resto.values()) t.getWorld().dropItemNaturally(t.getLocation(), r);
                }
            }
        }, 1L, 1L);
        s.sendMessage("§e[PopTotem] §7Totem fatto scoppiare a §f" + t.getName() + "§7, controllo...");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        return out;
    }

    private static boolean totem(ItemStack i) { return i != null && i.getType() == Material.TOTEM_OF_UNDYING; }

    private static int conta(PlayerInventory inv) {
        int n = 0;
        for (ItemStack i : inv.getContents()) if (totem(i)) n += i.getAmount();
        return n;
    }
}
