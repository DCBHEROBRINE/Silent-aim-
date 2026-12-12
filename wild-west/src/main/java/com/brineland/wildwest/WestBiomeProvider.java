package com.brineland.wildwest;

import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.WorldInfo;
import java.util.List;

/** Deterministic, thread-safe four-biome selection for newly generated chunks. */
final class WestBiomeProvider extends BiomeProvider {
    private static final List<Biome> BIOMES = List.of(Biome.DESERT, Biome.SAVANNA, Biome.BADLANDS, Biome.WOODED_BADLANDS);
    @Override public Biome getBiome(WorldInfo world, int x, int y, int z) {
        return BIOMES.get(BiomeRegions.biomeIndex(world.getSeed(), x, z));
    }
    @Override public List<Biome> getBiomes(WorldInfo world) { return BIOMES; }

}
