package com.example.examplemod;

import com.example.examplemod.storage.ChunkScan;
import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;

public record RegionScan(HashMap<ChunkPos, ChunkScan> scans) {

    public static void encodeScans(HashMap<ChunkPos, ChunkScan> scans) {

    }
}
