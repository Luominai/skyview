package com.example.examplemod.storage;

import com.example.examplemod.Landmark;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * Contains a bunch of overloaded function to simplify access to this nested structure
 */
public class MapStorage {
    public HashMap<RegionPos, MapRegion> regions = new HashMap<>();
    public List<Landmark> landmarks = new ArrayList<>();
    public MapRegion get(RegionPos pos) { return regions.get(pos); }
    public MapChunk get(ChunkPos pos) {
        return regions.get(RegionPos.of(pos)).get(pos);
    }
//    public MapRegion computeIfAbsent(RegionPos pos) {  return regions.computeIfAbsent(pos, key -> new MapRegion()); }
//    public MapChunk computeIfAbsent(ChunkPos pos) {
//        return computeIfAbsent(RegionPos.of(pos)).chunks.computeIfAbsent(pos, key -> new MapChunk());
//    }
    public boolean containsKey(RegionPos pos) {
        return regions.containsKey(pos);
    }
    public boolean containsKey(ChunkPos pos) {
        RegionPos regionPos = RegionPos.of(pos);
        return containsKey(regionPos) && get(regionPos).containsKey(pos);
    }
    public boolean containsPos(int worldX, int worldZ) {
        ChunkPos pos = new ChunkPos(worldX >> 4, worldZ >> 4);
        return containsKey(pos);
    }
    public int height(int worldX, int worldZ) {
        ChunkPos pos = new ChunkPos(worldX >> 4, worldZ >> 4);
        return get(pos).height(Math.floorMod(worldX, 16), Math.floorMod(worldZ, 16));
    }
    public void put(ChunkPos pos, MapChunk chunk) {
        regions.computeIfAbsent(RegionPos.of(pos), key -> new MapRegion())
                .put(pos, chunk);
    }
    public void put(ChunkPos pos, ChunkScan surface) {
        regions.computeIfAbsent(RegionPos.of(pos), key -> new MapRegion())
                .put(pos, surface);
    }
    public void put(RegionPos pos, ResourceLocation texture) {
        regions.computeIfAbsent(pos, key -> {
            MapRegion region = new MapRegion();
            region.texture = texture;
            return region;
        });
    }
};