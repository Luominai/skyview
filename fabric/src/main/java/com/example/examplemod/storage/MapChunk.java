package com.example.examplemod.storage;

public record MapChunk(ChunkScan surface) {
    public int height(int x, int z) {
        return surface.height()[(x << 4) + z];
    }
    public int[] height() {
        return surface.height();
    }
}
