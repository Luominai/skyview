package com.example.examplemod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ReportedNbtException;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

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
}
