package com.example.examplemod.storage;

import java.util.BitSet;

public record ChunkScan(int[] height, boolean[] isWater, int minY, int maxY) {
    public void setHeight(int x, int z, int val) {
        height[(x << 4) + z] = val;
    }
    public void setWater(int x, int z, boolean val) {
        isWater[(x << 4) + z] = val;
    }
}
