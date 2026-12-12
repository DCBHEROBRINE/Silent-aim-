package com.brineland.wildwest;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class WestStructuresTest {
    ServerMock server; WildWestPlugin plugin; WestWorlds scope; World world;
    @BeforeEach void setup() {
        server=MockBukkit.mock(); server.addSimpleWorld("world"); plugin=MockBukkit.load(WildWestPlugin.class);
        scope=mock(WestWorlds.class); world=mock(World.class);
        when(scope.isWestWorld(world)).thenReturn(true);
        when(world.getMinHeight()).thenReturn(-64); when(world.getMaxHeight()).thenReturn(320);
        when(world.isChunkLoaded(anyInt(),anyInt())).thenReturn(true);
    }
    @AfterEach void teardown() {MockBukkit.unmock();}
    @Test void refusesWhenAnyBlockAboveNaturalGroundIsNotAir() {
        Block ground=mock(Block.class),blocked=mock(Block.class);
        when(ground.getType()).thenReturn(Material.SAND); when(blocked.getType()).thenReturn(Material.CHEST);
        when(world.getBlockAt(anyInt(),eq(64),anyInt())).thenReturn(ground);
        when(world.getBlockAt(anyInt(),intThat(y->y>64),anyInt())).thenReturn(blocked);
        assertFalse(new WestStructures(plugin,scope).place(world,0,64,0,"camp"));
        verify(blocked,never()).setType(any(),anyBoolean());
    }
    @Test void refusesUnloadedChunksBeforeAccessingBlocks() {
        when(world.isChunkLoaded(anyInt(),anyInt())).thenReturn(false);
        assertFalse(new WestStructures(plugin,scope).place(world,0,64,0,"ranch"));
        verify(world,never()).getBlockAt(anyInt(),anyInt(),anyInt());
    }
    @Test void placesCampOnFlatAirAboveNaturalBlocks() {
        Block ground=mock(Block.class),air=mock(Block.class);
        when(ground.getType()).thenReturn(Material.SAND); when(air.getType()).thenReturn(Material.AIR);
        when(world.getBlockAt(anyInt(),eq(64),anyInt())).thenReturn(ground);
        when(world.getBlockAt(anyInt(),intThat(y->y>64),anyInt())).thenReturn(air);
        assertTrue(new WestStructures(plugin,scope).place(world,0,64,0,"camp"));
        verify(ground,never()).setType(any(),anyBoolean());
        verify(air,atLeastOnce()).setType(any(),eq(false));
    }
    @Test void randomStructuresCanBeExplicitlyEnabledForExistingChunks() {
        plugin.getConfig().set("structures.auto-scatter",true);
        plugin.getConfig().set("structures.existing-chunks",true);
        plugin.getConfig().set("structures.minimum-spawn-distance",0);
        plugin.getConfig().set("structures.one-in-chunks",20);
        when(world.getSeed()).thenReturn(123L); when(world.getSpawnLocation()).thenReturn(new Location(world,0,64,0));
        Block ground=mock(Block.class),air=mock(Block.class);
        when(ground.getType()).thenReturn(Material.SAND); when(air.getType()).thenReturn(Material.AIR);
        when(world.getBlockAt(anyInt(),eq(64),anyInt())).thenReturn(ground);
        when(world.getBlockAt(anyInt(),intThat(y->y>64),anyInt())).thenReturn(air);
        when(world.getHighestBlockYAt(anyInt(),anyInt())).thenReturn(64);
        int cx=0,cz=0;
        while(new java.util.Random(123L ^ (cx*341873128712L) ^ (cz*132897987541L) ^ 0x57e57L).nextInt(20)!=0) cx++;
        Chunk chunk=mock(Chunk.class); when(chunk.getWorld()).thenReturn(world); when(chunk.getX()).thenReturn(cx); when(chunk.getZ()).thenReturn(cz);
        PersistentDataContainer data=mock(PersistentDataContainer.class); when(chunk.getPersistentDataContainer()).thenReturn(data);
        when(world.getChunkAt(cx,cz)).thenReturn(chunk);
        new WestStructures(plugin,scope).onChunk(new ChunkLoadEvent(chunk,false));
        server.getScheduler().performTicks(22);
        verify(data).set(any(NamespacedKey.class),eq(PersistentDataType.BYTE),eq((byte)1));
        verify(air,atLeastOnce()).setType(any(),eq(false));
    }
    @Test void existingChunksAreIgnoredWithoutExplicitOptIn() {
        plugin.getConfig().set("structures.auto-scatter",true);
        plugin.getConfig().set("structures.existing-chunks",false);
        Chunk chunk=mock(Chunk.class); when(chunk.getWorld()).thenReturn(world);
        new WestStructures(plugin,scope).onChunk(new ChunkLoadEvent(chunk,false));
        server.getScheduler().performTicks(22);
        verify(world,never()).getChunkAt(anyInt(),anyInt());
    }

    @Test void villageRefusesAnyUnloadedChunkBeforePlacing() {
        when(world.isChunkLoaded(anyInt(),anyInt())).thenReturn(false);
        assertFalse(new WestStructures(plugin,scope).place(world,0,64,0,"frontier_village"));
        verify(world,never()).getBlockAt(anyInt(),anyInt(),anyInt());
    }
    @Test void villagePlacesLightsOnFlatNaturalTerrain() {
        Block ground=mock(Block.class),air=mock(Block.class);
        when(ground.getType()).thenReturn(Material.SAND); when(air.getType()).thenReturn(Material.AIR);
        when(world.getBlockAt(anyInt(),eq(64),anyInt())).thenReturn(ground);
        when(world.getBlockAt(anyInt(),intThat(y->y>64),anyInt())).thenReturn(air);
        assertTrue(new WestStructures(plugin,scope).place(world,0,64,0,"frontier_village"));
        verify(air,atLeast(4)).setType(eq(Material.LANTERN),eq(false));
    }
}
