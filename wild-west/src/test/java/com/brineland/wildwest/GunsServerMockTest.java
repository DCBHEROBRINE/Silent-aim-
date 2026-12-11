package com.brineland.wildwest;

import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.bukkit.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import static org.junit.jupiter.api.Assertions.*;

class GunsServerMockTest {
    ServerMock server; WildWestPlugin plugin;
    @BeforeEach void setup() {server=MockBukkit.mock(); plugin=MockBukkit.load(WildWestPlugin.class);}
    @AfterEach void teardown() {MockBukkit.unmock();}
    @Test void recipesAndGunTagsExist() {
        assertNotNull(server.getRecipe(new NamespacedKey(plugin,"gun_revolver")));
        assertNotNull(server.getRecipe(new NamespacedKey(plugin,"ammo_revolver")));
        var gun=plugin.makeGun(WildWestPlugin.Gun.REVOLVER,0);
        assertEquals(Material.STICK,gun.getType());
        assertEquals("REVOLVER",gun.getItemMeta().getPersistentDataContainer().get(new NamespacedKey(plugin,"gun"),PersistentDataType.STRING));
        assertEquals(1,gun.getMaxStackSize());
        assertFalse(new ItemStack(Material.STICK).getItemMeta().getPersistentDataContainer().has(new NamespacedKey(plugin,"gun")));
    }
    @Test void catalogOpensAndIsNotAContainerToLoot() {
        PlayerMock player=server.addPlayer();
        assertTrue(server.dispatchCommand(player,"guns"));
        assertEquals(Material.STICK,player.getOpenInventory().getTopInventory().getItem(0).getType());
        assertEquals(Material.STONE_BUTTON,player.getOpenInventory().getTopInventory().getItem(9).getType());
    }
    @Test void reloadConsumesOnlyMatchingTaggedAmmunition() {
        PlayerMock player=server.addPlayer(); player.setSneaking(true);
        ItemStack gun=plugin.makeGun(WildWestPlugin.Gun.REVOLVER,0);
        var ammo=server.getRecipe(new NamespacedKey(plugin,"ammo_revolver")).getResult();
        var wrong=server.getRecipe(new NamespacedKey(plugin,"ammo_mp5")).getResult();
        player.getInventory().setItemInMainHand(gun);
        player.getInventory().setItem(1,ammo); player.getInventory().setItem(2,wrong);
        player.getInventory().setItem(3,new ItemStack(Material.STONE_BUTTON,10));
        var event=new PlayerInteractEvent(player,Action.RIGHT_CLICK_AIR,gun,null,null,EquipmentSlot.HAND);
        server.getPluginManager().callEvent(event);
        assertEquals(6,player.getInventory().getItemInMainHand().getItemMeta().getPersistentDataContainer().get(new NamespacedKey(plugin,"loaded"),PersistentDataType.INTEGER));
        assertEquals(2,player.getInventory().getItem(1).getAmount());
        assertEquals(8,player.getInventory().getItem(2).getAmount());
        assertEquals(10,player.getInventory().getItem(3).getAmount());
    }
}
