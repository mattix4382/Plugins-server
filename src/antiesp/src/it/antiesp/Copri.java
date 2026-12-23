package it.antiesp;

import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.world.chunk.*;
import com.github.retrooper.packetevents.protocol.world.chunk.impl.v_1_18.Chunk_v1_18;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.*;
import java.util.*;

/** Riempie di ardesia le sezioni sotto il limite e toglie chest, spawner e simili che ci stanno dentro. */
final class Copri {
    static Column copri(ClientVersion ver, Column c, int minY, int limite, int blocco) {
        BaseChunk[] s = c.getChunks();
        int quante = Math.min(s.length, (limite - minY) >> 4);
        if (quante <= 0) return null;
        BaseChunk[] n = s.clone();
        for (int i = 0; i < quante; i++) {
            if (!(s[i] instanceof Chunk_v1_18 v)) return null;
            n[i] = new Chunk_v1_18(ver, 4096, 0, new DataPalette(new SingletonPalette(blocco), null, PaletteType.CHUNK), v.getBiomeData());
        }
        List<TileEntity> t = new ArrayList<>();
        for (TileEntity e : c.getTileEntities()) if (e.getYShort() >= limite) t.add(e);
        return new Column(c.getX(), c.getZ(), c.isFullChunk(), n, t.toArray(new TileEntity[0]), c.getHeightmaps());
    }
}
