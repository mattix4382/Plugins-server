package org.bukkit; public interface ChunkSnapshot { org.bukkit.block.data.BlockData getBlockData(int x,int y,int z); boolean isSectionEmpty(int sy); }
