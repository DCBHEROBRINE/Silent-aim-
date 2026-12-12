package com.brineland.wildwest;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class GunDefinitionsTest {
    @Test void sevenDistinctGunsAndRecipes() {
        var guns=WildWestPlugin.Gun.values();
        assertEquals(7,guns.length);
        assertEquals(7,Arrays.stream(guns).map(g->g.dye).distinct().count());
        assertEquals(7,Arrays.stream(guns).map(WildWestPlugin.Gun::model).distinct().count());
    }
    @Test void everyGunHasSensiblePositiveStats() {
        for(var gun:WildWestPlugin.Gun.values()) {
            assertTrue(gun.magazine>0 && gun.damage>0 && gun.range>0 && gun.cooldown>0,gun.name());
            assertFalse(gun.label.isBlank());
        }
    }
}
