package com.example.examplemod;

import com.example.examplemod.storage.ChunkScan;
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
import java.util.HashMap;

public class SkyviewFileUtils {
    public static ChunkPos posFromPath(Path path) {
        String[] parts = path.getFileName().toString().split("\\.");
        return new ChunkPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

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

    public static ChunkScan loadChunkData(Path path) {
        try {
            CompoundTag nbt = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
            return new ChunkScan(
                    ChunkScan.decodeHeight(nbt.getIntArray("height")),
                    ChunkScan.decodeWater(nbt.getLongArray("water")),
                    nbt.getInt("minY"),
                    nbt.getInt("maxY")
            );
        } catch (IOException | ReportedNbtException e) {
            Skyview.LOGGER.error("Error loading %s".formatted(path));
        }
        return null;
    }

    public static void saveChunkData(ChunkScan data, Path path) {
        CompoundTag nbt = new CompoundTag();
        nbt.putIntArray("height", ChunkScan.encodeHeight(data.height()));
        nbt.putLongArray("water", ChunkScan.encodeWater(data.isWater()));
        nbt.putInt("minY", data.minY());
        nbt.putInt("maxY", data.maxY());
        try {
            Files.createDirectories(path.getParent());
            if (!Files.exists(path)) {
                Files.createFile(path);
            }
            NbtIo.writeCompressed(nbt, path);
//            Skyview.LOGGER.info("Saving data to %s".formatted(path.toString()));
        } catch (IOException e) {
            Skyview.LOGGER.error("Error writing %s".formatted(path.toString()));
        }
    }

    // encoding ChunkPos as a long is useful because we can store a list of ChunkPos as a LongArray in nbt
    // the alternative is making a 2d array in the nbt file, but I don't wanna do that
    public static long encodeChunkPos(ChunkPos pos) {
        return ((long) pos.x) << 32 | (pos.z & 0xffffffffL);
    }

    public static int decodeChunkX(long chunkPos) {
        return (int)(chunkPos >> 32);
    }

    public static int decodeChunkZ(long chunkPos) {
        return (int)chunkPos;
    }

    public static CompoundTag encodeChunkScan(ChunkScan scan, ChunkPos pos) {
        CompoundTag chunkScanTag = new CompoundTag();
        chunkScanTag.putIntArray("height", ChunkScan.encodeHeight(scan.height()));
        chunkScanTag.putLongArray("water", ChunkScan.encodeWater(scan.isWater()));
        chunkScanTag.putInt("minY", scan.minY());
        chunkScanTag.putInt("maxY", scan.maxY());
        chunkScanTag.putInt("x", pos.x);
        chunkScanTag.putInt("z", pos.z);
        return chunkScanTag;
    }

    public static void saveRegionData(RegionScan regionData, Path path) {
        CompoundTag nbt = new CompoundTag();
        ListTag data = new ListTag();
        regionData.scans().forEach(((pos, chunkScan) -> {
            data.add(encodeChunkScan(chunkScan, pos));
        }));
        nbt.put("data", data);

        try {
            Files.createDirectories(path.getParent());
            if (!Files.exists(path)) {
                Files.createFile(path);
            }
            NbtIo.writeCompressed(nbt, path);
//            Skyview.LOGGER.info("Saving data to %s".formatted(path.toString()));
        } catch (IOException e) {
            Skyview.LOGGER.error("Error writing %s".formatted(path.toString()));
        }
    }

    public static RegionScan loadRegionData(Path path) {
        try {
            RegionScan region = new RegionScan(new HashMap<>());
            CompoundTag nbt = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
            ListTag data = (ListTag) nbt.get("data");
            for (CompoundTag chunkScanTag : (CompoundTag[]) data.toArray()) {
                ChunkPos pos = new ChunkPos(chunkScanTag.getInt("x"), chunkScanTag.getInt("z"));
                ChunkScan scan = new ChunkScan(
                        ChunkScan.decodeHeight(chunkScanTag.getIntArray("height")),
                        ChunkScan.decodeWater(chunkScanTag.getLongArray("water")),
                        chunkScanTag.getInt("minY"),
                        chunkScanTag.getInt("maxY")
                );
                region.scans().put(pos, scan);
            }
            return region;
        } catch (IOException | ReportedNbtException e) {
            Skyview.LOGGER.error("Error loading %s".formatted(path));
        }
        return null;
    }
}
