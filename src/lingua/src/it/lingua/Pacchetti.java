package it.lingua;

import io.netty.channel.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Guarda i pacchetti che partono verso un giocatore e ne traduce i testi. Se qualcosa va storto parte l'originale. */
final class Pacchetti {
    static final String NOME = "eclipse_lingua";
    private static final Set<String> QUALI = Set.of("ClientboundSystemChatPacket", "ClientboundSetActionBarTextPacket", "ClientboundSetTitleTextPacket",
        "ClientboundSetSubtitleTextPacket", "ClientboundOpenScreenPacket", "ClientboundContainerSetContentPacket", "ClientboundContainerSetSlotPacket",
        "ClientboundSetCursorItemPacket", "ClientboundSetPlayerInventoryPacket", "ClientboundBossEventPacket", "ClientboundSetObjectivePacket",
        "ClientboundSetPlayerTeamPacket", "ClientboundSetScorePacket", "ClientboundTabListPacket", "ClientboundPlayerInfoUpdatePacket",
        "ClientboundSetEntityDataPacket", "ClientboundDisconnectPacket", "ClientboundBundlePacket");

    private final Motore motore;
    private final Map<UUID, String> lingue;
    private final Logger log;
    private final Set<String> segnalati = ConcurrentHashMap.newKeySet();
    private Class<?> componente, oggetto;
    private Method inKyori, inGioco, copia, specchio, daSpecchio;
    private Object unsafe;
    private Method nuovo;

    Pacchetti(Motore m, Map<UUID, String> lingue, Logger log) { this.motore = m; this.lingue = lingue; this.log = log; }

    private static Object campo(Object o, String nome) throws Exception {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
            for (Field f : c.getDeclaredFields()) if (f.getName().equals(nome)) { f.setAccessible(true); return f.get(o); }
        throw new NoSuchFieldException(nome + " in " + o.getClass().getName());
    }

    /** Trova la funzione statica dal nome: accetta anche parametri piu' larghi (in Paper 26 asBukkitCopy vuole un ItemInstance). */
    private static Method trova(Class<?> dove, String nome, Class<?> dato, Class<?> ridato) throws NoSuchMethodException {
        for (Method m : dove.getMethods())
            if (m.getName().equals(nome) && Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 1
                && m.getParameterTypes()[0].isAssignableFrom(dato) && ridato.isAssignableFrom(m.getReturnType())) return m;
        throw new NoSuchMethodException(dove.getName() + "." + nome);
    }

    /** Prepara tutto all'avvio e fa una prova vera, cosi' se manca qualcosa si vede subito nel log. */
    void prepara() {
        Class<?> cb = org.bukkit.Bukkit.getServer().getClass();
        ClassLoader cl = cb.getClassLoader();
        try {
            Class<?> comp = Class.forName("net.minecraft.network.chat.Component", false, cl);
            Class<?> ponte = Class.forName("io.papermc.paper.adventure.PaperAdventure", true, cl);
            inKyori = trova(ponte, "asAdventure", comp, Component.class);
            inGioco = trova(ponte, "asVanilla", Component.class, comp);
            componente = comp;
        } catch (Throwable t) { avviso("i testi", t); }
        try {   // se questo non va, i testi si traducono lo stesso
            Class<?> ogg = Class.forName("net.minecraft.world.item.ItemStack", false, cl);
            Class<?> cis = Class.forName(cb.getPackageName() + ".inventory.CraftItemStack", true, cl);
            specchio = trova(cis, "asBukkitCopy", ogg, ItemStack.class);
            daSpecchio = trova(cis, "asNMSCopy", ItemStack.class, ogg);
            oggetto = ogg;
        } catch (Throwable t) { avviso("gli oggetti", t); }
        try {
            Class<?> u = Class.forName("sun.misc.Unsafe");
            Field f = u.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            unsafe = f.get(null);
            nuovo = u.getMethod("allocateInstance", Class.class);
        } catch (Throwable t) { avviso("la copia dei pacchetti", t); }
        log.info("Prova: testi " + prova(this::provaTesto) + ", messaggi " + prova(() -> provaMessaggio(cl)) + ", oggetti " + prova(this::provaOggetto));
    }

    private interface Test { boolean fai() throws Exception; }
    private String prova(Test t) {
        try { return t.fai() ? "ok" : "NO"; }
        catch (Throwable e) { if (e instanceof InvocationTargetException i && i.getCause() != null) e = i.getCause(); return "NO (" + e + ")"; }
    }
    private static final String IT = "§cInventario pieno.", EN = "Inventory full.";
    private static String piano(Component c) {
        StringBuilder b = new StringBuilder(c instanceof net.kyori.adventure.text.TextComponent t ? t.content() : "");
        for (Component f : c.children()) b.append(piano(f));
        return b.toString();
    }
    private boolean provaTesto() throws Exception {
        Object o = inGioco.invoke(null, Component.text(IT));
        return piano((Component) inKyori.invoke(null, cambia(o, "en", false, 0))).equals(EN);
    }
    private boolean provaMessaggio(ClassLoader cl) throws Exception {
        Class<?> c = Class.forName("net.minecraft.network.protocol.game.ClientboundSystemChatPacket", true, cl);
        Object o = c.getConstructor(componente, boolean.class).newInstance(inGioco.invoke(null, Component.text(IT)), false);
        Object n = cambia(o, "en", true, 0);
        return n != o && piano((Component) inKyori.invoke(null, c.getMethod("content").invoke(n))).equals(EN);
    }
    private boolean provaOggetto() throws Exception {
        ItemStack i = ItemStack.of(org.bukkit.Material.PAPER, 1);
        ItemMeta m = i.getItemMeta();
        m.displayName(Component.text(IT));
        m.lore(List.of(Component.text(IT)));
        i.setItemMeta(m);
        ItemMeta n = ((ItemStack) specchio.invoke(null, cambia(daSpecchio.invoke(null, i), "en", false, 0))).getItemMeta();
        return piano(n.displayName()).equals(EN) && piano(n.lore().get(0)).equals(EN);
    }

    void collega(Player p) {
        try {
            Object mano = p.getClass().getMethod("getHandle").invoke(p);
            Channel canale = (Channel) campo(campo(campo(mano, "connection"), "connection"), "channel");
            ChannelPipeline tubo = canale.pipeline();
            if (tubo.get(NOME) != null) tubo.remove(NOME);
            tubo.addBefore("packet_handler", NOME, new Filtro(p.getUniqueId()));
        } catch (Throwable t) { avviso("collegamento", t); }
    }

    void stacca(Player p) {
        try {
            Object mano = p.getClass().getMethod("getHandle").invoke(p);
            ChannelPipeline tubo = ((Channel) campo(campo(campo(mano, "connection"), "connection"), "channel")).pipeline();
            if (tubo.get(NOME) != null) tubo.remove(NOME);
        } catch (Throwable ignored) { }
    }

    private final Map<String, java.util.concurrent.atomic.AtomicInteger> errori = new ConcurrentHashMap<>();
    /** un errore ogni tanto non spegne niente; dopo 200 dello stesso tipo quel pacchetto si lascia stare */
    private boolean spento(String nome) { var n = errori.get(nome); return n != null && n.get() >= 200; }

    private void avviso(String dove, Throwable t) {
        if (t instanceof InvocationTargetException i && i.getCause() != null) t = i.getCause();
        if (segnalati.add(dove)) log.warning("Non traduco " + dove + ": " + t + (t.getStackTrace().length > 0 ? " @ " + t.getStackTrace()[0] : ""));
    }

    private final class Filtro extends ChannelOutboundHandlerAdapter {
        private final UUID chi;
        Filtro(UUID chi) { this.chi = chi; }
        @Override
        public void write(ChannelHandlerContext x, Object m, ChannelPromise pr) throws Exception {
            Object n = m;
            String nome = m.getClass().getSimpleName();
            if (QUALI.contains(nome) && !spento(nome)) {
                try { n = cambia(m, lingue.getOrDefault(chi, "it"), nome.equals("ClientboundSystemChatPacket"), 0); }
                catch (Throwable t) { errori.computeIfAbsent(nome, k -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet(); avviso(nome, t); n = m; }
            }
            super.write(x, n, pr);
        }
    }

    /** ridà lo stesso oggetto se non c'era niente da tradurre */
    Object cambia(Object o, String l, boolean chat, int livello) throws Exception {
        if (o == null || livello > 8 || o instanceof Enum<?>) return o;
        if (componente != null && componente.isInstance(o)) {
            Component n = motore.traduci((Component) inKyori.invoke(null, o), l, chat);
            return n == null ? o : inGioco.invoke(null, n);
        }
        if (oggetto != null && oggetto.isInstance(o)) return oggetto(o, l);
        if (o instanceof Optional<?> q) {
            if (q.isEmpty()) return o;
            Object n = cambia(q.get(), l, chat, livello + 1);
            return n == q.get() ? o : Optional.of(n);
        }
        if (o instanceof List<?> q) {
            List<Object> n = null;
            int i = 0;
            for (Object v : q) {
                Object z = cambia(v, l, chat, livello + 1);
                if (z != v && n == null) n = new ArrayList<>(q);
                if (z != v) n.set(i, z);
                i++;
            }
            return n == null ? o : n;
        }
        Class<?> c = o.getClass();
        String k = c.getName();
        if (!(k.startsWith("net.minecraft.network.protocol.") || k.startsWith("net.minecraft.network.chat.numbers.")
            || k.startsWith("net.minecraft.network.syncher.SynchedEntityData$"))) return o;
        if (livello > 0 && k.endsWith("Packet") && !QUALI.contains(c.getSimpleName())) return o;   // pacchetti dentro a un gruppo
        boolean ch = chat || c.getSimpleName().equals("ClientboundSystemChatPacket");
        return c.isRecord() ? record(o, c, l, ch, livello) : classe(o, c, l, ch, livello);
    }

    private static final Map<Class<?>, Object[]> RECORD = new ConcurrentHashMap<>();   // {Constructor, Method[]}
    private static final Map<Class<?>, Field[]> CAMPI = new ConcurrentHashMap<>();

    private Object record(Object o, Class<?> c, String l, boolean chat, int livello) throws Exception {
        Object[] i = RECORD.get(c);
        if (i == null) {
            RecordComponent[] rc = c.getRecordComponents();
            Class<?>[] tipi = new Class<?>[rc.length];
            Method[] leggi = new Method[rc.length];
            for (int j = 0; j < rc.length; j++) { tipi[j] = rc[j].getType(); leggi[j] = rc[j].getAccessor(); leggi[j].setAccessible(true); }
            Constructor<?> k = c.getDeclaredConstructor(tipi);
            k.setAccessible(true);
            RECORD.put(c, i = new Object[] {k, leggi});
        }
        Method[] leggi = (Method[]) i[1];
        Object[] v = new Object[leggi.length];
        boolean si = false;
        for (int j = 0; j < v.length; j++) {
            Object a = leggi[j].invoke(o), n = cambia(a, l, chat, livello + 1);
            if (n != a && adatto(leggi[j].getReturnType(), n)) si = true; else n = a;
            v[j] = n;
        }
        return si ? ((Constructor<?>) i[0]).newInstance(v) : o;
    }

    private Object classe(Object o, Class<?> c, String l, boolean chat, int livello) throws Exception {
        Field[] f = CAMPI.get(c);
        if (f == null) {
            List<Field> t = new ArrayList<>();
            for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass())
                for (Field x : k.getDeclaredFields()) if (!Modifier.isStatic(x.getModifiers())) { x.setAccessible(true); t.add(x); }
            CAMPI.put(c, f = t.toArray(new Field[0]));
        }
        Object r = null;
        for (Field x : f) {
            if (x.getType().isPrimitive()) continue;
            Object a = x.get(o), n = cambia(a, l, chat, livello + 1);
            if (n == a || !adatto(x.getType(), n)) continue;
            if (r == null) {   // copia: lo stesso pacchetto puo' andare anche ad altri giocatori
                r = nuovo.invoke(unsafe, c);
                for (Field y : f) y.set(r, y.get(o));
            }
            x.set(r, n);
        }
        return r == null ? o : r;
    }

    private static boolean adatto(Class<?> tipo, Object n) { return tipo.isInstance(n); }

    private Object oggetto(Object nms, String l) throws Exception {
        ItemStack i = (ItemStack) specchio.invoke(null, nms);
        if (i == null || !i.hasItemMeta()) return nms;
        ItemMeta m = i.getItemMeta();
        if (m == null) return nms;
        boolean si = false;
        if (m.hasDisplayName()) {
            Component n = motore.traduci(m.displayName(), l, false);
            if (n != null) { m.displayName(n); si = true; }
        }
        if (m.hasLore()) {
            List<Component> lore = m.lore();
            if (lore != null) {
                List<Component> r = new ArrayList<>(lore);
                boolean q = false;
                for (int j = 0; j < r.size(); j++) {
                    Component n = motore.traduci(r.get(j), l, false);
                    if (n != null) { r.set(j, n); q = true; }
                }
                if (q) { m.lore(r); si = true; }
            }
        }
        if (!si) return nms;
        i.setItemMeta(m);
        return daSpecchio.invoke(null, i);
    }
}
