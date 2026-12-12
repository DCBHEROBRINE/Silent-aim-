package com.brineland.wildwest;
import org.bukkit.*;
import org.bukkit.block.Block;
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
}
