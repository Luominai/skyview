package com.example.examplemod;

import com.example.examplemod.storage.*;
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
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;

/**
 * For handling client-side map information / functions. Includes rendering, saving/loading, keybinds
 */
public class SkyviewClient implements ClientModInitializer {
    public static final KeyMapping OPEN_MAP = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.skyview.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, "category.skyview"));
    public static final HashMap<ResourceKey<Level>, MapStorage> MAPS = new HashMap<>();
    public static Path saveFolder = null;
    public static int NUM_COLORS = 16;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register((mc) -> {
            while (OPEN_MAP.consumeClick()) {
                mc.setScreen(new MapScreen2());
            }
        });
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            ChunkPos pos = chunk.getPos();
            MapStorage map = SkyviewClient.getMap(world.dimension());
            // ask the server for info only if we don't already have it client side
            if (!map.containsKey(pos)) {
                ClientPlayNetworking.send(new ChunkScanC2SPacket(pos.x, pos.z, chunk.getLevel().dimension()));
            }
        });
        ClientPlayConnectionEvents.JOIN.register(((handler, sender, client) -> {
            // connect to integrated vs dedicated server
            // this gets a folder containing subfolders for each dimension
            Path folder = client.isLocalServer() ?
                    SaveManager.getFolder(client.getSingleplayerServer()) :
                    SaveManager.getFolder(client.getCurrentServer());
            // save this folder so we can reference it on disconnect
            SkyviewClient.saveFolder = folder;
            try {
                // create directory if it doesn't exist
                Files.createDirectories(folder);
                // iterate over the dimensions, loading data for each
                for (Path dimSubfolder : Files.list(folder).toList()) {
                    String subfolderName = dimSubfolder.getFileName().toString();
                    ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(subfolderName));

                    // iterate over the .dat files inside
                    MapStorage map = SaveManager.loadMap(dimSubfolder);
                    MAPS.put(dim, map);
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            // save chunk data to disk
            SkyviewClient.MAPS.forEach((dim, map) -> {
                Path dimSubfolder = saveFolder.resolve(dim.location().getPath());
                SaveManager.saveMap(map, dimSubfolder);
                // clear map data so it doesn't carry over between worlds
                // note: we don't clear SkyviewClient.MAPS. This means there are still entries in the map for each dimension
                // but the MapStorage objects in those classes have empty data and texture hashmaps
                // keeping those empty entries means we don't need to allocate new Hashmaps when switching worlds
                map.regions.clear();
                Skyview.LOGGER.info("Saved chunks successfully for %s".formatted(dim.location().getPath()));
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(ChunkScanS2CPacket.ID, (payload, context) -> {
            ChunkPos pos = new ChunkPos(payload.chunkX(), payload.chunkZ());
            MapStorage map = SkyviewClient.getMap(payload.dim());
            ChunkScan surface = new ChunkScan(payload.height(), payload.isWater(), payload.minY(), payload.maxY());

            MapChunk chunk = new MapChunk(surface);
            // bake and store a texture based on the data
            chunk.texture = bake(payload.height(), payload.isWater(), payload.minY(), payload.maxY(), SkyviewClient.NUM_COLORS);

            // store the data client-side
            map.put(pos, chunk);
            chunk.isDirty = true;
//            Skyview.LOGGER.info("baked chunk at %s".formatted(pos.toString()));
        });
    }

    public static MapStorage getMap(ResourceKey<Level> dim) {
        return SkyviewClient.MAPS.computeIfAbsent(
                dim,
                k -> new MapStorage()
        );
    }

    public static ResourceLocation bake(MapRegion region) {
        DynamicTexture chunkTexture = region.texture == null ?
                new DynamicTexture(512, 512, true) :
                (DynamicTexture) Minecraft.getInstance().getTextureManager().getTexture(region.texture);
        NativeImage pixels = chunkTexture.getPixels();
        region.chunks.forEach(((pos, chunk) -> {
            // check if the chunk has already been drawn to avoid duplicate work
            if (chunk.isDrawn) {
                return;
            }

            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int pixelX = (pos.getRegionLocalX() << 4) + x;
                    int pixelZ = (pos.getRegionLocalZ() << 4) + z;
                    int color = getColorFromHeight(chunk.height(x, z), chunk.isWater(x, z), chunk.surface.minY(), chunk.surface.maxY(), SkyviewClient.NUM_COLORS);
                    pixels.setPixelRGBA(pixelX, pixelZ, color);
                }
            }
            chunk.isDrawn = true;
        }));
        chunkTexture.upload();
        return Minecraft.getInstance().getTextureManager().register("skyview/map", chunkTexture);
    }

    public static ResourceLocation bake(ChunkScan scan) {
        return bake(scan.height(), scan.isWater(), scan.minY(), scan.maxY(), SkyviewClient.NUM_COLORS);
    }

    public static ResourceLocation bake(int[] heightData, boolean[] waterData, int minY, int maxY, int numColors) {
        DynamicTexture chunkTexture = new DynamicTexture(16, 16, true);
        NativeImage pixels = chunkTexture.getPixels();
        int prevColor = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int height = heightData[(x << 4) + z];
                boolean isWater = waterData[(x << 4) + z];
                assert chunkTexture.getPixels() != null;
                int color = getColorFromHeight(height, isWater, minY, maxY, numColors);
                assert pixels != null;
                if (z > 0) {
                    if (prevColor != color) {
                        if (isWater && waterData[(x << 4) + z - 1]) {
                            pixels.setPixelRGBA(x, z, 0xFF444444);
                        }
                        else {
                            pixels.setPixelRGBA(x, z, 0xFFDDDDDD);
                        }
                        prevColor = color;
                        continue;
                    }
                }
                if (x > 0) {
                    if (color != pixels.getPixelRGBA(x - 1, z) &&
                            pixels.getPixelRGBA(x - 1, z) != 0xFFDDDDDD &&
                            pixels.getPixelRGBA(x - 1, z) != 0xFF444444
                    ) {
                        if (isWater && waterData[((x - 1) << 4) + z]) {
                            pixels.setPixelRGBA(x, z, 0xFF444444);
                        }
                        else {
                            pixels.setPixelRGBA(x, z, 0xFFDDDDDD);
                        }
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
        if (isWater) {
//            int waterValue = isWater ? value + 2 * band : value;
            return FastColor.ARGB32.color(255, value, value/2, value/2);
        }
        return FastColor.ARGB32.color(255, value, value, value);
    }
}
