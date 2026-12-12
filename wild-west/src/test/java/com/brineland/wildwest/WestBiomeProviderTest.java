package com.brineland.wildwest;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class WestBiomeProviderTest {
    @Test void deterministicAndWithinFourBiomes() {
        Set<Integer> found=new HashSet<>();
        for(int x=-16000;x<=16000;x+=257) for(int z=-16000;z<=16000;z+=311) {
            int b=BiomeRegions.biomeIndex(724,x,z);
            assertTrue(b>=0 && b<4); assertEquals(b,BiomeRegions.biomeIndex(724,x,z)); found.add(b);
        }
        assertEquals(Set.of(0,1,2,3),found);
    }
    @Test void handlesCoordinateExtremes() {
        for(int x:new int[]{Integer.MIN_VALUE,-1,0,1,Integer.MAX_VALUE})
            for(int z:new int[]{Integer.MIN_VALUE,-1,0,1,Integer.MAX_VALUE})
                assertTrue(BiomeRegions.biomeIndex(19,x,z)>=0 && BiomeRegions.biomeIndex(19,x,z)<4);
    }
}
