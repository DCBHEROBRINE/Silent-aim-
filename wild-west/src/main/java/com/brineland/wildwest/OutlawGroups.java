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
    static int additional(Random random,int min,int max,double rareChance,int rareMax,int available) {
        int low=Math.max(1,Math.min(7,min));
        int high=Math.max(low,Math.min(7,max));
        double probability=Double.isFinite(rareChance)?Math.max(0,Math.min(1,rareChance)):0;
        int rareHigh=Math.max(high,Math.min(7,rareMax));
        int total;
        if(rareHigh>high && random.nextDouble()<probability)
            total=high+1+random.nextInt(rareHigh-high);
        else total=low+random.nextInt(high-low+1);
        return Math.min(Math.max(0,available),total-1);
    }
}
