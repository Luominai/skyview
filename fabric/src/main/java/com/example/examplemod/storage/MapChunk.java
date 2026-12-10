package com.example.examplemod.storage;

import net.minecraft.resources.ResourceLocation;

public class MapChunk {
    public ChunkScan surface = null;
    public ResourceLocation texture = null;
    public boolean isDirty = false;
    public boolean isDrawn = false;

    public MapChunk(ChunkScan surface) {
        this.surface = surface;
    }
    public int height(int x, int z) {
        return surface.height()[(x << 4) + z];
    }
    public boolean isWater(int x, int z) {
        return surface.isWater()[(x << 4) + z];
    }
    public int[] height() {
        return surface.height();
    }
}
