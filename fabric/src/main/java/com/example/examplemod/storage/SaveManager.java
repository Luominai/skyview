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

/**
 * r.{regionX}.{regionZ}.dat {
 *     "chunks": [
 *          "x": int
 *          "z": int
 *          "surface": {
 *              "height": int[]
 *              "water": long[]
 *              "minY": int
 *              "maxY": int
 *          }
 *     ]
 * }
 */

public class SaveManager {
    public static void saveMap(MapStorage map, Path path) {
        map.regions.forEach(((regionPos, mapRegion) -> {
            CompoundTag nbt = encode(mapRegion);
            try {
                Files.createDirectories(path.getParent());
                if (!Files.exists(path)) {
                    NbtIo.writeCompressed(nbt, path);
                }
            }
            catch (IOException e) {
                Skyview.LOGGER.error("Error writing %s".formatted(path.toString()));
            }
        }));
    }
    public static MapStorage loadMap(Path path) {
        MapStorage map = new MapStorage();
        try {
            Files.list(path).forEach(file -> {
                try {
                    CompoundTag nbt = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
                    RegionPos pos = RegionPos.from(path);
                    MapRegion region = decodeRegion(nbt);
                    map.regions.put(pos, region);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return map;
    }

    public static long[] encode(boolean[] arr) {
        BitSet data = new BitSet(256);
        for (int i = 0; i < 256; i++) {
            data.set(i, arr[i]);
        }
        return data.toLongArray();
    }
    public static boolean[] decode(long[] arr) {
        boolean[] water = new boolean[256];
        BitSet bits = BitSet.valueOf(arr);
        for (int i = 0; i < 256; i++) {
            water[i] = bits.get(i);
        }
        return water;
    }

    public static CompoundTag encode(ChunkScan surface) {
        CompoundTag nbt = new CompoundTag();
        nbt.putIntArray("height", surface.height());
        nbt.putLongArray("water", encode(surface.isWater()));
        nbt.putInt("minY", surface.minY());
        nbt.putInt("maxY", surface.maxY());
        return nbt;
    }
    public static ChunkScan decodeSurface(CompoundTag nbt) {
        return new ChunkScan(
                nbt.getIntArray("height"),
                decode(nbt.getLongArray("water")),
                nbt.getInt("minY"),
                nbt.getInt("maxY")
        );
    }

    public static CompoundTag encode(MapChunk chunk) {
        CompoundTag nbt = new CompoundTag();
        nbt.put("surface", encode(chunk.surface()));
        return nbt;
    }
    public static MapChunk decodeChunk(CompoundTag nbt) {
        return new MapChunk(
                decodeSurface((CompoundTag) nbt.get("surface"))
        );
    }

    public static CompoundTag encode(MapRegion region) {
        CompoundTag nbt = new CompoundTag();
        ListTag chunks = new ListTag();
        region.chunks.forEach((pos, chunk) -> {
            CompoundTag tag = encode(chunk);
            tag.putInt("x", pos.x);
            tag.putInt("z", pos.z);
            chunks.add(tag);
        });
        nbt.put("chunks", chunks);
        return nbt;
    }
    public static MapRegion decodeRegion(CompoundTag nbt) {
        MapRegion region = new MapRegion();
        ListTag chunks = nbt.getList("chunks", Tag.TAG_COMPOUND);
        chunks.forEach(tag -> {
            CompoundTag cTag = (CompoundTag) tag;
            ChunkPos pos = new ChunkPos(cTag.getInt("x"), cTag.getInt("z"));
            MapChunk chunk = decodeChunk(cTag);
            region.chunks.put(pos, chunk);
        });
        return region;
    }

//    public static CompoundTag encode(MapStorage map) {
//        CompoundTag nbt = new CompoundTag();
//        ListTag regions = new ListTag();
//        map.regions.forEach(((pos, region) -> {
//            CompoundTag tag = encode(region);
//            tag.putInt("x", pos.x);
//            tag.putInt("z", pos.z);
//            regions.add(tag);
//        }));
//        nbt.put("regions", regions);
//        return nbt;
//    }
//    public static MapStorage decodeMap(CompoundTag nbt) {
//        MapStorage map = new MapStorage();
//        ListTag regions = nbt.getList("regions", Tag.TAG_COMPOUND);
//        regions.forEach((tag) -> {
//            CompoundTag cTag = (CompoundTag) tag;
//            RegionPos pos = new RegionPos(cTag.getInt("x"), cTag.getInt("z"));
//            MapRegion region = decodeRegion(cTag);
//        });
//        return map;
//    }
}
