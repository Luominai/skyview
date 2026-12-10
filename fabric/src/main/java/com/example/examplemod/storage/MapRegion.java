package com.example.examplemod.storage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;

public class MapRegion {
    public HashMap<ChunkPos, MapChunk> chunks = new HashMap<>();
    public ResourceLocation texture = null;

    public MapChunk get(ChunkPos pos) {
        return chunks.get(pos);
    }
    public boolean containsKey(ChunkPos pos) {
        return chunks.containsKey(pos);
    }
    public void put(ChunkPos pos, MapChunk chunk) {
        chunks.put(pos, chunk);
    }
    public void put(ChunkPos pos, ChunkScan surface) {
        chunks.computeIfAbsent(pos, key -> new MapChunk(surface));
    }
}
