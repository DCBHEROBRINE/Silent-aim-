package com.brineland.wildwest;

import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

/** Preserve vanilla terrain, caves, structures and decorations while selecting four biomes. */
final class WestTerrainGenerator extends ChunkGenerator {
    @Override public BiomeProvider getDefaultBiomeProvider(WorldInfo worldInfo) { return new WestBiomeProvider(); }
    @Override public boolean shouldGenerateNoise() { return true; }
    @Override public boolean shouldGenerateSurface() { return true; }
    @Override public boolean shouldGenerateCaves() { return true; }
    @Override public boolean shouldGenerateDecorations() { return true; }
    @Override public boolean shouldGenerateMobs() { return true; }
    @Override public boolean shouldGenerateStructures() { return true; }
}
