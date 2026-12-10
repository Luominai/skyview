package com.example.examplemod.storage;

import com.example.examplemod.RegionScan;
import com.example.examplemod.Skyview;
import net.minecraft.nbt.*;
import net.minecraft.world.level.ChunkPos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.HashMap;

public class SaveManager {
    public static void saveMap(MapStorage map, Path path) {
        map.regions.forEach(((regionPos, mapRegion) -> {

        }));
    }

    public static long[] encode(boolean[] arr) {
        BitSet data = new BitSet(256);
        for (int i = 0; i < 256; i++) {
            data.set(i, arr[i]);
        }
        return data.toLongArray();
    }

    public static CompoundTag encode(ChunkScan surface) {
        CompoundTag nbt = new CompoundTag();
        nbt.putIntArray("height", surface.height());
        nbt.putLongArray("water", encode(surface.isWater()));
        return nbt;
    }

    public static CompoundTag encode(MapChunk chunk) {
        CompoundTag nbt = new CompoundTag();
        nbt.put("surface", encode(chunk.surface()));
        return nbt;
    }

    public static CompoundTag encode(MapRegion region) {
        CompoundTag nbt = new CompoundTag();
        region.chunks.forEach((pos, chunk) -> {
            nbt.put("chunk", encode(chunk));
            nbt.putInt("x", pos.x);
            nbt.putInt("z", pos.z);
        });
        return nbt;
    }

    public static CompoundTag encode(MapStorage map) {
        CompoundTag nbt = new CompoundTag();
        map.regions.forEach(((pos, region) -> {
            nbt.put("region", encode(region));
        }));
        return nbt;
    }
}
