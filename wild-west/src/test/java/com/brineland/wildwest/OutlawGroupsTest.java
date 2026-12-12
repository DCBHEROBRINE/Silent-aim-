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

    @org.junit.jupiter.api.Test void normalAndRareBandsStayWithinRequestedSizes() {
        java.util.Random normal=new java.util.Random(15), rare=new java.util.Random(16);
        for(int i=0;i<1000;i++) {
            int n=OutlawGroups.additional(normal,3,5,0,7,50)+1;
            int r=OutlawGroups.additional(rare,3,5,1,7,50)+1;
            org.junit.jupiter.api.Assertions.assertTrue(n>=3 && n<=5);
            org.junit.jupiter.api.Assertions.assertTrue(r>=6 && r<=7);
        }
        org.junit.jupiter.api.Assertions.assertEquals(1,OutlawGroups.additional(normal,3,5,1,7,1));
    }
}
