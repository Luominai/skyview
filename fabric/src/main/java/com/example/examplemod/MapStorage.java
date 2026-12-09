package com.example.examplemod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;

public record MapStorage(HashMap<ChunkPos, ResourceLocation> textures, HashMap<ChunkPos, ChunkScan> data) {};
