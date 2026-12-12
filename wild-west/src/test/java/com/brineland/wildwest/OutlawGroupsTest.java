package com.brineland.wildwest;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OutlawGroupsTest {
    @Test void sizeIncludesLeaderAndRespectsCapacity() {
        Random random=new Random(3);
        for(int i=0;i<200;i++) {
            int n=OutlawGroups.additional(random,2,4,30);
            assertTrue(n>=1 && n<=3);
            assertTrue(OutlawGroups.additional(random,2,4,1)<=1);
        }
        assertEquals(0,OutlawGroups.additional(random,2,4,0));
    }
    @Test void badConfigurationIsSafelyClamped() {
        assertEquals(7,OutlawGroups.additional(new Random(0),Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE));
        assertEquals(0,OutlawGroups.additional(new Random(0),-5,-4,-1));
        assertEquals(3,OutlawGroups.additional(new Random(0),4,2,10));
    }
}
