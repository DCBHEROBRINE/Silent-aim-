package com.brineland.wildwest;
import java.util.Random;

/** Group-size calculation: includes the leader, limits population and bad config. */
final class OutlawGroups {
    private OutlawGroups() { }
    static int additional(Random random,int min,int max,int available) {
        int low=Math.max(1,Math.min(8,min));
        int high=Math.max(low,Math.min(8,max));
        int total=low+random.nextInt(high-low+1);
        return Math.min(Math.max(0,available),total-1);
    }
}
