package com.brineland.wildwest;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.bukkit.FluidCollisionMode;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import java.util.UUID;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class OutlawSpawnMockTest {
    ServerMock server; WildWestPlugin plugin; WestWorlds scope; World world;
    @BeforeEach void setup() {
        server=MockBukkit.mock(); server.addSimpleWorld("world"); plugin=MockBukkit.load(WildWestPlugin.class);
        plugin.getConfig().set("bandits.spawn-chance",1.0);
        plugin.getConfig().set("bandits.groups.rare-chance",0.0);
        plugin.getConfig().set("bandits.groups.min-size",3); plugin.getConfig().set("bandits.groups.max-size",3);
        scope=mock(WestWorlds.class); world=mock(World.class); when(scope.isWestWorld(world)).thenReturn(true);
        when(world.getMinHeight()).thenReturn(-64); when(world.getMaxHeight()).thenReturn(320);
        when(world.isChunkLoaded(anyInt(),anyInt())).thenReturn(true);
        Block air=mock(Block.class),ground=mock(Block.class);
        when(air.getType()).thenReturn(Material.AIR); when(ground.getType()).thenReturn(Material.SAND);
        when(world.getBlockAt(anyInt(),anyInt(),anyInt())).thenAnswer(inv->((int)inv.getArgument(1)==64)?ground:air);
        Horse horse=mock(Horse.class); when(horse.addPassenger(any())).thenReturn(true);
        when(world.spawn(any(Location.class),eq(Horse.class))).thenReturn(horse);
    }
    private Monster outlaw(EntityType type) {
        Monster m=mock(Monster.class); when(m.getType()).thenReturn(type); when(m.getWorld()).thenReturn(world);
        when(m.isValid()).thenReturn(true); when(m.getUniqueId()).thenReturn(UUID.randomUUID());
        when(m.getLocation()).thenReturn(new Location(world,0.5,65,0.5));
        when(m.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        when(m.getEquipment()).thenReturn(mock(EntityEquipment.class)); return m;
    }
    @AfterEach void teardown() {MockBukkit.unmock();}
    @Test void naturalSpawnCreatesTwoArmedCompanions() {
        Monster leader=outlaw(EntityType.ZOMBIE), a=outlaw(EntityType.HUSK), b=outlaw(EntityType.SKELETON);
        when(world.spawnEntity(any(Location.class),any(EntityType.class),eq(CreatureSpawnEvent.SpawnReason.CUSTOM))).thenReturn(a,b);
        Bandits bandits=new Bandits(plugin,scope);
        try {
            bandits.onSpawn(new CreatureSpawnEvent(leader,CreatureSpawnEvent.SpawnReason.NATURAL));
            server.getScheduler().performOneTick();
            verify(world,times(2)).spawnEntity(any(Location.class),any(EntityType.class),eq(CreatureSpawnEvent.SpawnReason.CUSTOM));
            verify(leader.getEquipment()).setItemInMainHand(any());
            verify(a.getEquipment()).setItemInMainHand(any());
            verify(b.getEquipment()).setItemInMainHand(any());
        } finally {bandits.shutdown();}
    }
    @Test void armedOutlawDamagesNearbyPlayerOnClearShot() {
        plugin.getConfig().set("bandits.groups.enabled",false);
        Monster leader=outlaw(EntityType.ZOMBIE);
        Player player=mock(Player.class);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getLocation()).thenReturn(new Location(world,4.5,65,0.5));
        when(player.getEyeLocation()).thenReturn(new Location(world,4.5,66.5,0.5));
        when(leader.getEyeLocation()).thenReturn(new Location(world,0.5,66.5,0.5));
        when(leader.getNearbyEntities(anyDouble(),anyDouble(),anyDouble())).thenReturn(java.util.List.of(player));
        when(leader.hasLineOfSight(player)).thenReturn(true);
        when(world.rayTrace(any(Location.class),any(Vector.class),anyDouble(),eq(FluidCollisionMode.NEVER),eq(true),anyDouble(),any())).thenReturn(new RayTraceResult(new Vector(4,66,0),player));
        Bandits bandits=new Bandits(plugin,scope);
        try (org.mockito.MockedStatic<Bukkit> bukkit=mockStatic(Bukkit.class, CALLS_REAL_METHODS)) {
            bukkit.when(()->Bukkit.getEntity(leader.getUniqueId())).thenReturn(leader);
            bandits.onSpawn(new CreatureSpawnEvent(leader,CreatureSpawnEvent.SpawnReason.NATURAL));
            server.getScheduler().performTicks(45);
            verify(player,atLeastOnce()).damage(eq(5.0),eq(leader));
        } finally {bandits.shutdown();}
    }

    @Test void spawnEggAlsoProducesArmedGroupForInGameTesting() {
        Monster leader=outlaw(EntityType.HUSK), a=outlaw(EntityType.ZOMBIE), b=outlaw(EntityType.SKELETON);
        when(world.spawnEntity(any(Location.class),any(EntityType.class),eq(CreatureSpawnEvent.SpawnReason.CUSTOM))).thenReturn(a,b);
        Bandits bandits=new Bandits(plugin,scope);
        try {
            bandits.onSpawn(new CreatureSpawnEvent(leader,CreatureSpawnEvent.SpawnReason.SPAWNER_EGG));
            server.getScheduler().performOneTick();
            verify(world,times(2)).spawnEntity(any(Location.class),any(EntityType.class),eq(CreatureSpawnEvent.SpawnReason.CUSTOM));
            verify(leader.getEquipment()).setItemInMainHand(any());
        } finally {bandits.shutdown();}
    }

}
