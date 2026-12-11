package com.brineland.wildwest;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.*;
import org.bukkit.*;
import org.bukkit.persistence.PersistentDataType;
import static org.junit.jupiter.api.Assertions.*;
class TurretsMockTest {
    ServerMock server; WildWestPlugin plugin;
    @BeforeEach void setup(){server=MockBukkit.mock();plugin=MockBukkit.load(WildWestPlugin.class);}
    @AfterEach void teardown(){MockBukkit.unmock();}
    @Test void adminCanGiveMarkedUnstackableTurret() {
        var p=server.addPlayer();server.dispatchCommand(server.getConsoleSender(),"turret give "+p.getName());
        var item=p.getInventory().getItem(0);assertNotNull(item);assertEquals(Material.STICK,item.getType());assertEquals(1,item.getMaxStackSize());
        assertTrue(item.getItemMeta().getPersistentDataContainer().has(new NamespacedKey(plugin,"turret_item"),PersistentDataType.BYTE));
    }
    @Test void ordinaryPlayerCannotGiveTurrets(){
        var p=server.addPlayer();p.setOp(false);server.dispatchCommand(p,"turret give "+p.getName());assertNull(p.getInventory().getItem(0));
    }
}
