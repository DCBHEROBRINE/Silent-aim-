package com.brineland.wildwest;
import org.bukkit.entity.*;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class BanditTypesTest {
    ServerMock server; WildWestPlugin plugin;
    @BeforeEach void setup() { server=MockBukkit.mock(); server.addSimpleWorld("world"); plugin=MockBukkit.load(WildWestPlugin.class); }
    @AfterEach void teardown() {MockBukkit.unmock();}
    @Test void supportsThreeTypesButNeverCitizensNpcs() {
        var bandits=new Bandits(plugin,new WestWorlds(plugin));
        try {
            Monster mob=mock(Monster.class);
            for(EntityType type:new EntityType[]{EntityType.ZOMBIE,EntityType.HUSK,EntityType.SKELETON,EntityType.PIGLIN,EntityType.ZOMBIFIED_PIGLIN}) {
                when(mob.getType()).thenReturn(type); assertTrue(bandits.supported(mob));
            }
            when(mob.getType()).thenReturn(EntityType.CREEPER); assertFalse(bandits.supported(mob));
            when(mob.getType()).thenReturn(EntityType.ZOMBIE); when(mob.hasMetadata("NPC")).thenReturn(true);
            assertFalse(bandits.supported(mob));
        } finally {bandits.shutdown();}
    }
}
