package it.sistemaend;

/** La fontana col portale di ritorno, uguale a quella del gioco. Coordinate rispetto al centro del portale. */
final class Fontana {
    /** blocco da mettere, oppure null se li decide il terreno normale */
    static String blocco(int x, int y, int z) {
        if (x == 0 && z == 0 && y >= 0 && y <= 3) return "minecraft:bedrock";
        if (y == 2 && Math.abs(x) + Math.abs(z) == 1)
            return "minecraft:wall_torch[facing=" + (x == 1 ? "east" : x == -1 ? "west" : z == 1 ? "south" : "north") + "]";
        if (y < -1) return null;
        int d = x * x + y * y + z * z;
        boolean dentro = d < 6.25;
        if (!dentro && d >= 12.25) return null;
        if (y < 0) return dentro ? "minecraft:bedrock" : "minecraft:end_stone";
        if (y > 0) return "minecraft:air";
        return dentro ? "minecraft:end_portal" : "minecraft:bedrock";
    }
}
