package com.example.examplemod;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ReportedNbtException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;

/**
 * For handling client-side map information / functions. Includes rendering, saving/loading, keybinds
 */
public class SkyviewClient implements ClientModInitializer {
    public static final KeyMapping OPEN_MAP = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.skyview.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, "category.skyview"));
    public static HashMap<ChunkPos, ResourceLocation> mapTextures = new HashMap<ChunkPos, ResourceLocation>();
    public static HashMap<ChunkPos, ChunkScan> mapData = new HashMap<>();

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register((mc) -> {
            while (OPEN_MAP.consumeClick()) {
                mc.setScreen(new MapScreen());
            }
        });
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            ChunkPos pos = chunk.getPos();
            // ask the server for info only if we don't already have it client side
            if (!mapData.containsKey(pos)) {
                ClientPlayNetworking.send(new ChunkScanC2SPacket(pos.x, pos.z));
            }
        });
        ClientPlayConnectionEvents.JOIN.register(((handler, sender, client) -> {
            // connect to integrated vs dedicated server
            Path folder = client.isLocalServer() ? getFolder(client.getSingleplayerServer()) : getFolder(client.getCurrentServer());
            try {
                for (Path path : Files.list(folder).toList()) {
                    ChunkPos pos = posFromPath(path);
                    ChunkScan data = loadChunkData(path);
                    if (data != null) {
                        mapData.put(pos, data);
                    }
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            // disconnect from integrated vs dedicated server
            Path folder = client.isLocalServer() ? getFolder(client.getSingleplayerServer()) : getFolder(client.getCurrentServer());
            // save chunk data to disk
            Skyview.mapData.forEach((pos, data) -> {
                // check if a file with this data already exists. The nature of this data is that it doesn't need to be modified once loaded
                Path filename = folder.resolve("c.%s.%s.dat".formatted(pos.x, pos.z));
                if (!Files.exists(filename)) {
                    saveChunkData(pos, data, folder.toFile());
                }
            });
            // clear map data so it doesn't carry over between worlds
            Skyview.mapData.clear();
            Skyview.map.clear();
            Skyview.LOGGER.info("Saved chunks successfully");
        });
        ClientPlayNetworking.registerGlobalReceiver(ChunkScanS2CPacket.ID, (payload, context) -> {
            int minY = context.client().level.getMinBuildHeight();
            int maxY = context.client().level.getMaxBuildHeight();
            ChunkPos pos = new ChunkPos(payload.chunkX(), payload.chunkZ());
            // store the data client-side
            mapData.put(pos, new ChunkScan(payload.height(), payload.isWater()));
            // bake a texture based on the data
            ResourceLocation texture = bake(payload.height(), payload.isWater(), minY, maxY, 32);
            // store the texture
            mapTextures.put(pos, texture);
            Skyview.LOGGER.info("baked chunk at %s".formatted(pos.toString()));
        });
    }

    public static ChunkPos posFromPath(Path path) {
        String[] parts = path.getFileName().toString().split("\\.");
        return new ChunkPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    public static Path getFolder(ServerData server) {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve(Skyview.ID)
                .resolve(server.ip);
    }

    public static Path getFolder(IntegratedServer server) {
        return DimensionType.getStorageFolder(Level.OVERWORLD, server.getWorldPath(LevelResource.ROOT))
                .resolve("data")
                .resolve(Skyview.ID);
    }

    public static ChunkScan loadChunkData(Path path) {
        try {
            CompoundTag nbt = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
            return new ChunkScan(
                    ChunkScan.decodeHeight(nbt.getIntArray("height")),
                    ChunkScan.decodeWater(nbt.getLongArray("water"))
            );
        } catch (IOException | ReportedNbtException e) {
            Skyview.LOGGER.error("Error loading %s".formatted(path));
        }
        return null;
    }

    public static void saveChunkData(ChunkPos pos, ChunkScan data, File file) {
        CompoundTag nbt = new CompoundTag();
        nbt.putIntArray("height", ChunkScan.encodeHeight(data.height()));
        nbt.putLongArray("water", ChunkScan.encodeWater(data.isWater()));
        try {
            NbtIo.writeCompressed(nbt, file.toPath());
            Skyview.LOGGER.info("Saving data to %s".formatted(file.getAbsoluteFile()));
        } catch (IOException e) {
            Skyview.LOGGER.error("Error writing terrain data file for %s %s.".formatted(pos.x, pos.z));
        }
    }

    public static ResourceLocation bake(int[][] heightData, boolean[][] waterData, int minY, int maxY, int numColors) {
        DynamicTexture chunkTexture = new DynamicTexture(16, 16, true);
        NativeImage pixels = chunkTexture.getPixels();
        int prevColor = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int height = heightData[x][z];
                boolean isWater = waterData[x][z];
                assert chunkTexture.getPixels() != null;
                int color = getColorFromHeight(height, isWater, minY, maxY, numColors);
                assert pixels != null;
                if (z > 0) {
                    if (prevColor != color) {
                        pixels.setPixelRGBA(x, z, 0xFFDDDDDD);
                        prevColor = color;
                        continue;
                    }
                }
                if (x > 0) {
                    if (color != pixels.getPixelRGBA(x - 1, z) && pixels.getPixelRGBA(x - 1, z) != 0xFFDDDDDD) {
                        pixels.setPixelRGBA(x, z, 0xFFDDDDDD);
                        prevColor = color;
                        continue;
                    }
                }
                pixels.setPixelRGBA(x, z, color);
                prevColor = color;
            }
        }
        chunkTexture.upload();
        return Minecraft.getInstance().getTextureManager().register("skyview/map", chunkTexture);
    }

    public static int getColorFromHeight(int height, boolean isWater, int minY, int maxY, int numColors) {
        int blocksPerBand = ((maxY - minY) / numColors);
        int band = (height - minY) / blocksPerBand;
        int value = (255 / numColors) * band;
        int waterValue = isWater ? value + 2 * band : value;
        return FastColor.ARGB32.color(255, waterValue, value, value);
    }
}
