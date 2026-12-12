package com.brineland.wildwest;

import org.bukkit.Material;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.*;

class ServerMenusTest {
    ServerMock server; WildWestPlugin plugin;
    @BeforeEach void setup() {server=MockBukkit.mock();server.addSimpleWorld("world");plugin=MockBukkit.load(WildWestPlugin.class);}
    @AfterEach void teardown(){MockBukkit.unmock();}
    @Test void rulesAndAdminMenusOpen() {
        PlayerMock player=server.addPlayer();player.setOp(true);
        assertTrue(server.dispatchCommand(player,"rules"));
        assertEquals(Material.PAPER,player.getOpenInventory().getTopInventory().getItem(0).getType());
        assertTrue(server.dispatchCommand(player,"admin"));
        assertEquals(Material.SUNFLOWER,player.getOpenInventory().getTopInventory().getItem(10).getType());
    }
    @Test void warpMenuShowsSavedWarp() {
        PlayerMock player=server.addPlayer();player.setOp(true);
        assertTrue(server.dispatchCommand(player,"setwarp test"));
        assertTrue(server.dispatchCommand(player,"warp"));
        assertEquals(Material.COMPASS,player.getOpenInventory().getTopInventory().getItem(0).getType());
    }
    @Test void directMessageCanBeRepliedTo() {
        PlayerMock a=server.addPlayer("Alice"), b=server.addPlayer("Bob");
        assertTrue(server.dispatchCommand(a,"msg Bob hello"));
        assertTrue(server.dispatchCommand(b,"reply hi"));
    }
}
