package com.example.examplemod.storage;

import java.util.BitSet;

public record ChunkScan(int[] height, boolean[] isWater, int minY, int maxY) {
    public static int[] encodeHeight(int[][] height) {
        int[] data = new int[256];
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                data[(x << 4) + z] = height[x][z];
            }
        }
        return data;
    }

    public static int[][] decodeHeight(int[] data) {
        int[][] height = new int[16][16];
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                height[x][z] = data[(x << 4) + z];
            }
        }
        return height;
    }

    public static long[] encodeWater(boolean[][] water) {
        BitSet data = new BitSet(256);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                data.set((x << 4) + z, water[x][z]);
            }
        }
        return data.toLongArray();
    }

    public static boolean[][] decodeWater(long[] data) {
        boolean[][] water = new boolean[16][16];
        BitSet bits = BitSet.valueOf(data);

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                water[x][z] = bits.get((x << 4) + z);
            }
        }
        return water;
    }
}
