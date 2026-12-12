package com.brineland.wildwest;

import org.bukkit.World;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import static org.junit.jupiter.api.Assertions.*;

class MainWorldMockTest {
    ServerMock server; WildWestPlugin plugin;
    @BeforeEach void setup() {
        server=MockBukkit.mock(); server.addSimpleWorld("world");
        plugin=MockBukkit.load(WildWestPlugin.class);
    }
    @AfterEach void teardown() { MockBukkit.unmock(); }
    @Test void noCustomWorldGeneratorIsExposed() {
        assertNull(plugin.getDefaultWorldGenerator("world",null));
        assertNull(plugin.getDefaultBiomeProvider("world",null));
        assertNull(plugin.getCommand("westworld"));
    }
    @Test void mainWorldIsEligibleForBanditsWithoutCreatingExtraWorld() {
        World main=server.getWorlds().get(0);
        var worlds=new WestWorlds(plugin);
        assertTrue(worlds.isWestWorld(main));
        assertFalse(worlds.isWestWorld(server.addSimpleWorld("unregistered_world")));
    }
}
