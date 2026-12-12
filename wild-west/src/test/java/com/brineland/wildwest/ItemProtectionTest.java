package com.brineland.wildwest;
import org.bukkit.*;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.*;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.*;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class ItemProtectionTest {
    ServerMock server;WildWestPlugin plugin;
    @BeforeEach void setup(){server=MockBukkit.mock();server.addSimpleWorld("world");plugin=MockBukkit.load(WildWestPlugin.class);}
    @AfterEach void teardown(){MockBukkit.unmock();}
    @Test void ammunitionCannotBePlacedButOrdinaryButtonsCan() {
        ItemStack ammo=server.getRecipe(new NamespacedKey(plugin,"ammo_revolver")).getResult();
        BlockPlaceEvent marked=mock(BlockPlaceEvent.class);when(marked.getItemInHand()).thenReturn(ammo);
        plugin.onPlaceAmmo(marked);verify(marked).setCancelled(true);
        BlockPlaceEvent plain=mock(BlockPlaceEvent.class);when(plain.getItemInHand()).thenReturn(new ItemStack(Material.STONE_BUTTON));
        plugin.onPlaceAmmo(plain);verify(plain,never()).setCancelled(true);
    }
    @Test void gunsCannotBeUsedInRecipesOrAsMeleeSticks(){
        ItemStack gun=plugin.makeGun(WildWestPlugin.Gun.REVOLVER,0);
        CraftingInventory inv=mock(CraftingInventory.class);when(inv.getMatrix()).thenReturn(new ItemStack[]{gun});
        PrepareItemCraftEvent craft=mock(PrepareItemCraftEvent.class);when(craft.getInventory()).thenReturn(inv);
        plugin.onPrepareCraft(craft);verify(inv).setResult(null);
        PlayerMock p=server.addPlayer();p.getInventory().setItemInMainHand(gun);
        EntityDamageByEntityEvent hit=mock(EntityDamageByEntityEvent.class);when(hit.getDamager()).thenReturn(p);
        plugin.onGunMelee(hit);verify(hit).setCancelled(true);
    }
    @Test void scopeCanBeToggledAndRestoresWalkSpeed() {
        PlayerMock p=server.addPlayer();p.getInventory().setItemInMainHand(plugin.makeGun(WildWestPlugin.Gun.SNIPER,0));
        float before=p.getWalkSpeed();assertTrue(server.dispatchCommand(p,"scope"));assertTrue(p.getWalkSpeed()<before);
        assertTrue(server.dispatchCommand(p,"scope"));assertEquals(before,p.getWalkSpeed(),0.0001);
    }
}
