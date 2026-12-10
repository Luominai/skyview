package com.example.examplemod.storage;

import net.minecraft.world.level.ChunkPos;

import java.nio.file.Path;

/**
 * This is a copy of ChunkPos for organizational reasons (I love overloads)
 */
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
    public static RegionPos from(Path path) {
        String[] parts = path.getFileName().toString().split("\\.");
        return new RegionPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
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
    @Override
    public int hashCode() { return (new ChunkPos(x, z)).hashCode();}
    public String toString() {
        return "[" + this.x + ", " + this.z + "]";
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        } else {
            return !(object instanceof RegionPos regionPos) ? false : this.x == regionPos.x && this.z == regionPos.z;
        }
    }
}
