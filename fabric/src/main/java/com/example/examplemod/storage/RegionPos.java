package com.example.examplemod.storage;

import net.minecraft.world.level.ChunkPos;

public class RegionPos{
    public int x;
    public int z;
    public RegionPos(int x, int z) {
        this.x = x;
        this.z = z;
    }
    public static RegionPos of(ChunkPos pos) {
        return new RegionPos(pos.getRegionX(), pos.getRegionZ());
    }
    public int getMinBlockX() {
        return x << 9;
    }
    public int getMinBlockZ() {
        return x << 9;
    }
    public int getMaxBlockX() {
        return ((x + 1) << 9) - 1;
    }
    public int getMaxBlockZ() {
        return (z + 31) << 9 - 1;
    }
}
