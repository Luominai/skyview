package com.example.examplemod.storage;

import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;

/**
 * Contains a bunch of overloaded function to simplify access to this nested structure
 */
public class MapStorage {
    public HashMap<RegionPos, MapRegion> regions = new HashMap<>();

    public MapRegion get(RegionPos pos) {
        return regions.get(pos);
    }
    public MapChunk get(ChunkPos pos) {
        return regions.get(RegionPos.of(pos)).get(pos);
    }
    public boolean containsKey(RegionPos pos) {
        return regions.containsKey(pos);
    }
    public boolean containsKey(ChunkPos pos) {
        RegionPos regionPos = RegionPos.of(pos);
        return containsKey(regionPos) && get(regionPos).containsKey(pos);
    }
    public boolean containsPos(int worldX, int worldZ) {
        ChunkPos pos = new ChunkPos(worldX, worldZ);
        return containsKey(pos);
    }
    public int height(int worldX, int worldZ) {
        ChunkPos pos = new ChunkPos(worldX, worldZ);
        return get(pos).height(Math.floorMod(worldX, 16), Math.floorMod(worldZ, 16));
    }
};