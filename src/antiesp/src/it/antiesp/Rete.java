package it.antiesp;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.*;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.protocol.world.states.type.StateTypes;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import java.util.*;
import java.util.function.Consumer;

/** Ascolta i pacchetti in uscita. Se qualcosa va storto il pacchetto parte normale: mai rompere il gioco. */
final class Rete extends PacketListenerAbstract {
    private final Map<UUID, Stato> stati;
    private final int minY, limite;
    private final Consumer<String> log;
    private volatile boolean errore;
    private int blocco = -1;

    Rete(Map<UUID, Stato> stati, int minY, int limite, Consumer<String> log) {
        super(PacketListenerPriority.HIGH);
        this.stati = stati; this.minY = minY; this.limite = limite; this.log = log;
    }

    private static ClientVersion versione() { return PacketEvents.getAPI().getServerManager().getVersion().toClientVersion(); }

    /** id dell'ardesia in questa versione; 0 vuol dire che la libreria non la conosce */
    int blocco() {
        if (blocco < 0) blocco = WrappedBlockState.getDefaultState(versione(), StateTypes.DEEPSLATE).getGlobalId();
        return blocco;
    }

    @Override
    public void onPacketSend(PacketSendEvent e) {
        if (errore) return;
        PacketTypeCommon t = e.getPacketType();
        boolean chunk = t == PacketType.Play.Server.CHUNK_DATA;
        if (!chunk && t != PacketType.Play.Server.UNLOAD_CHUNK && t != PacketType.Play.Server.BLOCK_CHANGE && t != PacketType.Play.Server.MULTI_BLOCK_CHANGE
            && t != PacketType.Play.Server.BLOCK_ENTITY_DATA && t != PacketType.Play.Server.BLOCK_ACTION) return;
        UUID u = e.getUser() == null ? null : e.getUser().getUUID();
        Stato s = u == null ? null : stati.get(u);
        if (s == null) return;
        try {
            if (chunk) {
                // il Nether e l'End hanno un'altra altezza minima: li non si tocca niente
                if (!s.nascosto || e.getUser().getMinWorldHeight() != minY) {
                    if (s.coperti.isEmpty()) return;
                    Column c = new WrapperPlayServerChunkData(e).getColumn();
                    s.coperti.remove(Stato.chiave(c.getX(), c.getZ()));
                    return;
                }
                WrapperPlayServerChunkData w = new WrapperPlayServerChunkData(e);
                Column c = w.getColumn(), n = Copri.copri(versione(), c, minY, limite, blocco());
                if (n == null) return;
                w.setColumn(n);
                e.markForReEncode(true);
                s.coperti.put(Stato.chiave(c.getX(), c.getZ()), 0L);
                return;
            }
            if (s.coperti.isEmpty()) return;
            if (t == PacketType.Play.Server.UNLOAD_CHUNK) {
                WrapperPlayServerUnloadChunk w = new WrapperPlayServerUnloadChunk(e);
                s.coperti.remove(Stato.chiave(w.getChunkX(), w.getChunkZ()));
            } else if (t == PacketType.Play.Server.MULTI_BLOCK_CHANGE) {
                var p = new WrapperPlayServerMultiBlockChange(e).getChunkPosition();
                if (p.getY() * 16 < limite && s.coperti.containsKey(Stato.chiave(p.getX(), p.getZ()))) e.setCancelled(true);
            } else {
                var p = t == PacketType.Play.Server.BLOCK_CHANGE ? new WrapperPlayServerBlockChange(e).getBlockPosition()
                    : t == PacketType.Play.Server.BLOCK_ACTION ? new WrapperPlayServerBlockAction(e).getBlockPosition()
                    : new WrapperPlayServerBlockEntityData(e).getPosition();
                if (p.getY() < limite && s.coperti.containsKey(Stato.chiave(p.getX() >> 4, p.getZ() >> 4))) e.setCancelled(true);
            }
        } catch (Throwable x) {
            errore = true;
            log.accept("Errore, anti ESP spento fino al riavvio: " + x);
        }
    }
}
