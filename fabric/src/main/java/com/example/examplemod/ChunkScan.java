package com.example.examplemod;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ReportedNbtException;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.BitSet;

public record ChunkScan(int chunkX, int chunkZ, int[][] height, boolean[][] isWater) {
    public static Path getFolder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("data").resolve(Skyview.ID);
    }

    public static ChunkScan load(Path path) {
        String name = path.getFileName().toString();
        Skyview.LOGGER.info(name);
        String[] parts = name.split("\\.");
        int chunkX = Integer.parseInt(parts[1]);
        int chunkZ = Integer.parseInt(parts[2]);
        File dataFile = path.toFile();
        CompoundTag nbt = new CompoundTag();

        if (dataFile.exists()) {
            try {
                nbt = NbtIo.readCompressed(dataFile.toPath(), NbtAccounter.unlimitedHeap());
            } catch (IOException | ReportedNbtException e) {
                Skyview.LOGGER.error("Error loading terrain data file for %s %s.".formatted(chunkX, chunkZ));
            }
        }
        return new ChunkScan(
                chunkX, chunkZ,
                decodeHeight(nbt.getIntArray("height")),
                decodeWater(nbt.getLongArray("water"))
        );
    }

    public static ChunkScan load(int chunkX, int chunkZ) {
        File dataFile = new File(getFolder().toFile(), "c.%s.%s.dat".formatted(chunkX, chunkZ));
        CompoundTag nbt = new CompoundTag();
        if (dataFile.exists()) {
            try {
                nbt = NbtIo.readCompressed(dataFile.toPath(), NbtAccounter.unlimitedHeap());
            } catch (IOException | ReportedNbtException e) {
                Skyview.LOGGER.error("Error loading terrain data file for %s %s.".formatted(chunkX, chunkZ));
            }
        }
        return new ChunkScan(
                chunkX, chunkZ,
                decodeHeight(nbt.getIntArray("height")),
                decodeWater(nbt.getLongArray("water"))
        );
    }

    public static void save(ChunkScan chunk) {
        File file = new File(getFolder().toFile(), "c.%s.%s.dat".formatted(chunk.chunkX, chunk.chunkZ));
        CompoundTag nbt = new CompoundTag();
        nbt.putIntArray("height", encodeHeight(chunk.height));
        nbt.putLongArray("water", encodeWater(chunk.isWater));
        Util.ioPool().execute(() -> {
            try {
                NbtIo.writeCompressed(nbt, file.toPath());
                Skyview.LOGGER.info("Saving data to %s".formatted(file.getAbsoluteFile()));
            } catch (IOException e) {
                Skyview.LOGGER.error("Error writing terrain data file for %s %s.".formatted(chunk.chunkX, chunk.chunkZ));
            }
        });
    }

    public static int[] encodeHeight(int[][] height) {
        int[] data = new int[256];
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                data[(x << 4) + z] = height[x][z];
            }
        }
        return data;
    }

    public static int[][] decodeHeight(int[] data) {
        int[][] height = new int[16][16];
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                height[x][z] = data[(x << 4) + z];
            }
        }
        return height;
    }

    public static long[] encodeWater(boolean[][] water) {
        BitSet data = new BitSet(256);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                data.set((x << 4) + z, water[x][z]);
            }
        }
        return data.toLongArray();
    }

    public static boolean[][] decodeWater(long[] data) {
        boolean[][] water = new boolean[16][16];
        BitSet bits = BitSet.valueOf(data);

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                water[x][z] = bits.get((x << 4) + z);
            }
        }
        return water;
    }
}
