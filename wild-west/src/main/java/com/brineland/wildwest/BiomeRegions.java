package com.brineland.wildwest;

/** Pure biome selection logic; safe for concurrent world generation. */
final class BiomeRegions {
    // Voronoi-like regions with seed-dependent sites. No mutable shared noise generator.
    static int biomeIndex(long seed, int x, int z) {
        final int scale=768;
        int gx=Math.floorDiv(x,scale), gz=Math.floorDiv(z,scale);
        double best=Double.POSITIVE_INFINITY; long bestHash=0;
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            long h=mix(seed ^ ((long)(gx+dx)*0x9e3779b97f4a7c15L) ^ ((long)(gz+dz)*0xc2b2ae3d27d4eb4fL));
            double px=((long)gx+dx)*scale + ((h >>> 8) & 65535) / 65535.0*scale;
            double pz=((long)gz+dz)*scale + ((h >>> 24) & 65535) / 65535.0*scale;
            double distance=(px-x)*(px-x)+(pz-z)*(pz-z);
            if(distance<best) {best=distance; bestHash=h;}
        }
        return (int)Long.remainderUnsigned(bestHash,4);
    }
    private static long mix(long x) {
        x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;
        x=(x^(x>>>27))*0x94d049bb133111ebL;
        return x^(x>>>31);
    }
}
