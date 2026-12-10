package com.example.examplemod.storage;

import com.example.examplemod.Skyview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.HashMap;

/**
 * r.{regionX}.{regionZ}.dat {
 *     "chunks": [
 *          {
 *              "x": int,
 *              "z": int,
 *              "surface": {
 *                  "height": int[],
 *                  "water": long[],
 *                  "minY": int,
 *                  "maxY": int
 *              }
 *          }
 *     ]
 * }
 */

public class SaveManager {
    // for clients connected to a remote server
    public static Path getFolder(ServerData server) {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve(Skyview.ID)
                .resolve(server.ip);
    }
    public static Path getFolder(ServerData server, ResourceKey<Level> dim) {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve(Skyview.ID)
                .resolve(server.ip)
                .resolve(dim.location().getPath());
    }

    // for clients connected to an integrated server
    public static Path getFolder(IntegratedServer server) {
        return server.getWorldPath(LevelResource.ROOT)
                .resolve("data")
                .resolve(Skyview.ID);
    }
    public static Path getFolder(IntegratedServer server, ResourceKey<Level> dim) {
        return server.getWorldPath(LevelResource.ROOT)
                .resolve("data")
                .resolve(Skyview.ID)
                .resolve(dim.location().getPath());
    }

    // for dedicated servers
    public static Path getFolder(MinecraftServer server, ResourceKey<Level> dim) {
        return server.getServerDirectory()
                .resolve(Skyview.ID)
                .resolve(dim.location().getPath());
    }

    public static void saveMap(MapStorage map, Path path) {
        try {
            Files.createDirectories(path);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        map.regions.forEach((rPos, region) -> {
            try {
                NbtIo.writeCompressed(encode(region), path.resolve("r.%s.%s.dat".formatted(rPos.x, rPos.z)));
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
    }
    public static MapStorage loadMap(Path path) {
        MapStorage map = new MapStorage();
        try {
            Files.list(path).forEach(file -> {
                try {
                    CompoundTag nbt = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
                    RegionPos pos = RegionPos.from(file);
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
        nbt.put("surface", encode(chunk.surface));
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
}
