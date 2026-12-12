package com.brineland.wildwest;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.generator.WorldInfo;
import org.bukkit.block.Biome;
import java.util.Set;

class WestTerrainGeneratorTest {
    @Test void delegatesTerrainAndUsesOnlyFourBiomes() {
        var g=new WestTerrainGenerator();
        assertTrue(g.shouldGenerateNoise()); assertTrue(g.shouldGenerateSurface());
        assertTrue(g.shouldGenerateCaves()); assertTrue(g.shouldGenerateDecorations());
        assertTrue(g.shouldGenerateMobs()); assertTrue(g.shouldGenerateStructures());
        WorldInfo world=mock(WorldInfo.class); when(world.getSeed()).thenReturn(98765L);
        var p=g.getDefaultBiomeProvider(world);
        assertEquals(Set.of(Biome.DESERT,Biome.SAVANNA,Biome.BADLANDS,Biome.WOODED_BADLANDS),Set.copyOf(p.getBiomes(world)));
        for(int x=-2048;x<=2048;x+=211) for(int z=-2048;z<=2048;z+=211)
            assertTrue(p.getBiomes(world).contains(p.getBiome(world,x,80,z)));
    }
}
