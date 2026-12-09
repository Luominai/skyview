package com.example.examplemod;

import com.mojang.authlib.minecraft.client.MinecraftClient;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ReportedNbtException;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.BitSet;

public record ChunkScan(int[][] height, boolean[][] isWater, int minY, int maxY) {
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
