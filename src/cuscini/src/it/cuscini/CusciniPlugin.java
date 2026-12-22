package it.cuscini;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.color.DyeColor;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAttack;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.viaversion.viaversion.api.Via;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Chi ha una versione prima della 26.3 non ha il cuscino: qui lo vede come un cuscino vero
 * (1 x 0,25 blocchi, colore giusto) e chi si siede e' agganciato a un punto invisibile all'altezza esatta.
 */
public final class CusciniPlugin extends JavaPlugin {
    private static final int V1_10 = 210, V1_19_4 = 762, V1_20_2 = 764;
    private static final AtomicInteger ID = new AtomicInteger(1_900_000_000);

    private static final class Cuscino {
        int id, versione;
        UUID uuid;
        Vector3d pos;
        float yaw;
        String colore = "white";
        int sedile;
        double offsetUsato;
        int[] extra;
        int[] seduti = new int[0];
        boolean moderno() { return versione >= V1_19_4; }
    }

    private final Map<UUID, Map<Integer, Cuscino>> visti = new ConcurrentHashMap<>();
    private final Map<String, Integer> stati = new ConcurrentHashMap<>();
    /** Piedi del giocatore seduto rispetto alla base del cuscino: misurato sul server alla prima seduta. */
    private volatile double offset = 0.25 - 0.6;
    private volatile boolean misurato;
    private int server;
    private Ascolto ascolto;

    @Override
    public void onEnable() {
        server = Via.getAPI().getServerVersion().highestSupportedProtocolVersion().getVersion();
        for (DyeColor c : DyeColor.values()) {
            String n = c.name().toLowerCase(Locale.ROOT);
            stato(n + "_wool");
            stato(n + "_carpet");
        }
        ascolto = new Ascolto();
        PacketEvents.getAPI().getEventManager().registerListener(ascolto);
    }

    @Override
    public void onDisable() {
        if (ascolto != null) PacketEvents.getAPI().getEventManager().unregisterListener(ascolto);
    }

    /** Versione del giocatore se va corretto, altrimenti -1. */
    private int vecchio(User u) {
        UUID id = u == null ? null : u.getUUID();
        if (id == null || id.getMostSignificantBits() == 0L) return -1; // Bedrock: ci pensa Geyser
        int v = Via.getAPI().getPlayerVersion(id);
        return v >= V1_10 && v < server ? v : -1;
    }

    private int stato(String blocco) {
        return stati.computeIfAbsent(blocco, b -> {
            try { // numero esatto preso dal server
                Object dati = Bukkit.class.getMethod("createBlockData", String.class).invoke(null, "minecraft:" + b);
                Object st = dati.getClass().getMethod("getState").invoke(dati);
                Class<?> k = Class.forName("net.minecraft.world.level.block.state.BlockState");
                return (Integer) Class.forName("net.minecraft.world.level.block.Block").getMethod("getId", k).invoke(null, st);
            } catch (Throwable t) {
                return WrappedBlockState.getByString("minecraft:" + b).getGlobalId();
            }
        });
    }

    private static WrapperPlayServerSpawnEntity crea(int id, UUID uuid, EntityType tipo, Vector3d p, float yaw, int data) {
        return new WrapperPlayServerSpawnEntity(id, Optional.of(uuid), tipo, p, 0f, yaw, yaw, data, Optional.of(new Vector3d(0, 0, 0)));
    }

    private static WrapperPlayServerEntityMetadata dati(int id, EntityData<?>... d) {
        return new WrapperPlayServerEntityMetadata(id, new ArrayList<>(List.of(d)));
    }

    private static EntityData<Boolean> fermo() {
        return new EntityData<>(5, EntityDataTypes.BOOLEAN, true);
    }

    private void creaSedile(User u, Cuscino c) {
        c.offsetUsato = offset;
        double y = c.pos.getY() + offset + (c.versione >= V1_20_2 ? 0.6 : 0.35);
        u.writePacketSilently(crea(c.sedile, UUID.randomUUID(), EntityTypes.ARMOR_STAND, new Vector3d(c.pos.getX(), y, c.pos.getZ()), c.yaw, 0));
        u.writePacketSilently(dati(c.sedile,
                new EntityData<>(0, EntityDataTypes.BYTE, (byte) 0x20), // invisibile
                fermo(),
                new EntityData<>(15, EntityDataTypes.BYTE, (byte) (0x10 | 0x08)))); // marker: niente hitbox
    }

    private void creaCaduta(User u, Cuscino c, int id, UUID uuid, double dy) {
        Vector3d p = new Vector3d(c.pos.getX(), c.pos.getY() + dy, c.pos.getZ());
        u.writePacketSilently(crea(id, uuid, EntityTypes.FALLING_BLOCK, p, 0f, stato(c.colore + "_carpet")));
        u.writePacketSilently(dati(id, fermo()));
    }

    /** Parte che si vede, compresa l'entita' vera (quella cliccabile). */
    private void creaForma(User u, Cuscino c) {
        if (c.moderno()) {
            u.writePacketSilently(crea(c.id, c.uuid, EntityTypes.INTERACTION, c.pos, c.yaw, 0));
            u.writePacketSilently(dati(c.id,
                    new EntityData<>(8, EntityDataTypes.FLOAT, 1.0f),
                    new EntityData<>(9, EntityDataTypes.FLOAT, 0.25f),
                    new EntityData<>(10, EntityDataTypes.BOOLEAN, true)));
            u.writePacketSilently(crea(c.extra[0], UUID.randomUUID(), EntityTypes.BLOCK_DISPLAY, c.pos, c.yaw, 0));
            u.writePacketSilently(dati(c.extra[0],
                    new EntityData<>(11, EntityDataTypes.VECTOR3F, new Vector3f(-0.4995f, 0.0005f, -0.4995f)),
                    new EntityData<>(12, EntityDataTypes.VECTOR3F, new Vector3f(0.999f, 0.249f, 0.999f)),
                    new EntityData<>(23, EntityDataTypes.BLOCK_STATE, stato(c.colore + "_wool"))));
        } else { // prima della 1.19.4: 4 tappeti uno sull'altro = 0,25 blocchi
            creaCaduta(u, c, c.id, c.uuid, 0);
            for (int i = 0; i < c.extra.length; i++) creaCaduta(u, c, c.extra[i], UUID.randomUUID(), (i + 1) / 16.0);
        }
    }

    private void colora(User u, Cuscino c, String colore) {
        if (colore.equals(c.colore)) return;
        c.colore = colore;
        if (c.moderno()) {
            u.writePacketSilently(dati(c.extra[0], new EntityData<>(23, EntityDataTypes.BLOCK_STATE, stato(colore + "_wool"))));
        } else {
            int[] via = java.util.Arrays.copyOf(c.extra, c.extra.length + 1);
            via[c.extra.length] = c.id;
            u.writePacketSilently(new WrapperPlayServerDestroyEntities(via));
            creaForma(u, c);
        }
    }

    private void siedi(User u, Cuscino c) {
        if (Math.abs(c.offsetUsato - offset) > 0.005) {
            u.writePacketSilently(new WrapperPlayServerDestroyEntities(c.sedile));
            creaSedile(u, c);
        }
        u.writePacketSilently(new WrapperPlayServerSetPassengers(c.sedile, c.seduti));
    }

    /** Colore letto dal server: sicuro anche se il cuscino ha il colore di partenza (che non viene inviato). */
    private void controllaColore(User u, Cuscino c) {
        Bukkit.getScheduler().runTask(this, () -> {
            Entity e = Bukkit.getEntity(c.uuid);
            if (e == null) return;
            try {
                Object col = null;
                for (String m : new String[] {"getColor", "getDyeColor"}) {
                    try { col = metodo(e, m); } catch (NoSuchMethodException ignored) { }
                    if (col != null) break;
                }
                if (!(col instanceof Enum<?> en)) return;
                String nome = en.name().toLowerCase(Locale.ROOT);
                if (nome.equals(c.colore)) return;
                Map<Integer, Cuscino> m = visti.get(u.getUUID());
                if (m == null || m.get(c.id) != c) return;
                colora(u, c, nome);
                u.flushPackets();
            } catch (Throwable ignored) { }
        });
    }

    private static Object metodo(Object o, String nome) throws Exception {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass())
            for (Class<?> i : k.getInterfaces())
                try { return i.getMethod(nome).invoke(o); } catch (NoSuchMethodException ignored) { }
        return o.getClass().getMethod(nome).invoke(o);
    }

    /** Misura una volta sola l'altezza vera della seduta e, se serve, risistema chi la sta guardando. */
    private void misura(int[] seduti) {
        if (misurato) return;
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (misurato) return;
            for (Player p : Bukkit.getOnlinePlayers()) {
                boolean suo = false;
                for (int id : seduti) suo |= id == p.getEntityId();
                Entity v = suo ? p.getVehicle() : null;
                if (v == null || !v.getType().name().equals("CUSHION")) continue;
                double d = p.getLocation().getY() - v.getLocation().getY();
                if (d < -1 || d > 0.5) return;
                misurato = true;
                offset = d;
                getLogger().info(String.format(Locale.ROOT, "Altezza seduta: %.3f", d));
                for (Player q : Bukkit.getOnlinePlayers()) {
                    Map<Integer, Cuscino> m = visti.get(q.getUniqueId());
                    User u = m == null ? null : PacketEvents.getAPI().getPlayerManager().getUser(q);
                    if (u == null) continue;
                    for (Cuscino c : m.values()) if (c.seduti.length > 0) siedi(u, c);
                    u.flushPackets();
                }
                return;
            }
        }, 3L);
    }

    private final class Ascolto extends PacketListenerAbstract {
        Ascolto() { super(PacketListenerPriority.HIGHEST); }

        @Override
        public void onPacketSend(PacketSendEvent e) {
            try { invia(e); } catch (Throwable t) { getLogger().log(Level.WARNING, "Errore cuscino", t); }
        }

        private void invia(PacketSendEvent e) {
            PacketTypeCommon t = e.getPacketType();
            User u = e.getUser();
            if (t == PacketType.Play.Server.SPAWN_ENTITY) {
                int v = vecchio(u);
                if (v < 0) return;
                WrapperPlayServerSpawnEntity w = new WrapperPlayServerSpawnEntity(e);
                if (w.getEntityType() != EntityTypes.CUSHION) return;
                Cuscino c = new Cuscino();
                c.id = w.getEntityId();
                c.versione = v;
                c.uuid = w.getUUID().orElseGet(UUID::randomUUID);
                c.pos = w.getPosition();
                c.yaw = w.getYaw();
                c.sedile = ID.incrementAndGet();
                c.extra = new int[c.moderno() ? 1 : 3];
                for (int i = 0; i < c.extra.length; i++) c.extra[i] = ID.incrementAndGet();
                stato(c.colore + "_wool"); // se manca qualcosa fallisce qui, prima di annullare
                e.setCancelled(true);
                visti.computeIfAbsent(u.getUUID(), k -> new ConcurrentHashMap<>()).put(c.id, c);
                creaForma(u, c);
                creaSedile(u, c);
                controllaColore(u, c);
                return;
            }
            if (t == PacketType.Play.Server.RESPAWN || t == PacketType.Play.Server.JOIN_GAME) {
                if (u != null && u.getUUID() != null) visti.remove(u.getUUID());
                return;
            }
            Map<Integer, Cuscino> miei = u == null || u.getUUID() == null ? null : visti.get(u.getUUID());
            if (miei == null || miei.isEmpty()) return;
            if (t == PacketType.Play.Server.ENTITY_METADATA) {
                WrapperPlayServerEntityMetadata w = new WrapperPlayServerEntityMetadata(e);
                Cuscino c = miei.get(w.getEntityId());
                if (c == null) return;
                List<EntityData<?>> base = new ArrayList<>();
                for (EntityData<?> d : w.getEntityMetadata()) {
                    if (d.getValue() instanceof DyeColor col) colora(u, c, col.name().toLowerCase(Locale.ROOT));
                    if (d.getIndex() < 8 && d.getIndex() != 5) base.add(d);
                }
                e.setCancelled(true);
                if (!base.isEmpty()) u.writePacketSilently(new WrapperPlayServerEntityMetadata(c.id, base));
            } else if (t == PacketType.Play.Server.SET_PASSENGERS) {
                WrapperPlayServerSetPassengers w = new WrapperPlayServerSetPassengers(e);
                Cuscino c = miei.get(w.getEntityId());
                if (c == null) return;
                c.seduti = w.getPassengers();
                e.setCancelled(true);
                siedi(u, c);
                if (c.seduti.length > 0) misura(c.seduti);
            } else if (t == PacketType.Play.Server.DESTROY_ENTITIES) {
                List<Integer> via = new ArrayList<>();
                for (int id : new WrapperPlayServerDestroyEntities(e).getEntityIds()) {
                    Cuscino c = miei.remove(id);
                    if (c == null) continue;
                    via.add(c.sedile);
                    for (int x : c.extra) via.add(x);
                }
                if (!via.isEmpty()) u.writePacketSilently(new WrapperPlayServerDestroyEntities(via.stream().mapToInt(Integer::intValue).toArray()));
            }
        }

        /** Sotto la 1.19.4 si puo' cliccare anche uno dei tappeti finti: vale come il cuscino vero. */
        @Override
        public void onPacketReceive(PacketReceiveEvent e) {
            PacketTypeCommon t = e.getPacketType();
            boolean usa = t == PacketType.Play.Client.INTERACT_ENTITY;
            if (!usa && t != PacketType.Play.Client.ATTACK) return;
            User u = e.getUser();
            Map<Integer, Cuscino> miei = u == null || u.getUUID() == null ? null : visti.get(u.getUUID());
            if (miei == null || miei.isEmpty()) return;
            if (usa) {
                WrapperPlayClientInteractEntity w = new WrapperPlayClientInteractEntity(e);
                Integer vero = vero(miei, w.getEntityId());
                if (vero != null) { w.setEntityId(vero); e.markForReEncode(true); }
            } else {
                WrapperPlayClientAttack w = new WrapperPlayClientAttack(e);
                Integer vero = vero(miei, w.getEntityId());
                if (vero != null) { w.setEntityId(vero); e.markForReEncode(true); }
            }
        }

        private Integer vero(Map<Integer, Cuscino> miei, int id) {
            if (id < 1_900_000_000) return null;
            for (Cuscino c : miei.values()) for (int x : c.extra) if (x == id) return c.id;
            return null;
        }

        @Override
        public void onUserDisconnect(com.github.retrooper.packetevents.event.UserDisconnectEvent e) {
            if (e.getUser() != null && e.getUser().getUUID() != null) visti.remove(e.getUser().getUUID());
        }
    }
}
