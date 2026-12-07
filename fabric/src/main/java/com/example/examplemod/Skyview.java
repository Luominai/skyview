package com.example.examplemod;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class Skyview implements ModInitializer {
    public static final String ID = "skyview";
    public static final KeyMapping OPEN_MAP = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.skyview.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, "category.skyview"));
    public static final Logger LOGGER = LoggerFactory.getLogger(ID);
    public static final Map<ResourceKey<Level>, SurfaceScanner> SCANNERS = new HashMap<>();
    public static MinecraftServer server;
    public static HashMap<ChunkPos, ResourceLocation> map = new HashMap<ChunkPos, ResourceLocation>();
    public static HashMap<ChunkPos, ChunkScan> mapData = new HashMap<>();

    @Override
    public void onInitialize() {
        
        // This method is invoked by the Fabric mod loader when it is ready
        // to load your mod. You can access Fabric and Common code in this
        // project.

        // Use Fabric to bootstrap the Common mod.
        Constants.LOG.info("Hello Fabric world!");
        CommonClass.init();
        ClientTickEvents.END_CLIENT_TICK.register((mc) -> {
            while (OPEN_MAP.consumeClick()) {
                mc.setScreen(new MapScreen());
            }
        });
        CommandRegistrationCallback.EVENT.register(Skyview::scanChunk);
        PayloadTypeRegistry.playS2C().register(ChunkScanS2CPacket.ID, ChunkScanS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ChunkScanC2SPacket.ID, ChunkScanC2SPacket.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(ChunkScanS2CPacket.ID, (payload, context) -> {
            int minY = context.client().level.getMinBuildHeight();
            int maxY = context.client().level.getMaxBuildHeight();
            mapData.put(new ChunkPos(payload.chunkX(), payload.chunkZ()), new ChunkScan(
                    payload.chunkX(), payload.chunkZ(),
                    payload.height(), payload.isWater()
            ));
            bake(payload.chunkX(), payload.chunkZ(), payload.height(), payload.isWater(), minY, maxY, 32);
        });
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            ChunkPos pos = chunk.getPos();
            if (mapData.containsKey(pos)) {
                LOGGER.info("Loading chunk %s %s from mem".formatted(pos.x, pos.z));
                ChunkScan data = mapData.get(pos);
                bake(data.chunkX(), data.chunkZ(), data.height(), data.isWater(), world.getMinBuildHeight(), world.getMaxBuildHeight(), 32);
            }
            else {
                ClientPlayNetworking.send(new ChunkScanC2SPacket(pos.x, pos.z));
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(ChunkScanC2SPacket.ID, ((payload, context) -> {
            CompletableFuture.supplyAsync(() -> {
                scanChunk(context.server().overworld(), payload.chunkX(), payload.chunkZ());
                return null;
            });
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((clientPacketListener, minecraft) -> {
            Skyview.mapData.forEach((pos, data) -> {
                ChunkScan.save(data);
            });
        });
        ClientPlayConnectionEvents.INIT.register((handler, client) -> {
            try {
                Files.createDirectories(ChunkScan.getFolder());
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            try {
                for (Path path : Files.list(ChunkScan.getFolder()).toList()) {
                    ChunkScan cs = ChunkScan.load(path);
                    mapData.put(new ChunkPos(cs.chunkX(), cs.chunkZ()), cs);
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
        ServerLifecycleEvents.SERVER_STARTED.register((MinecraftServer server) -> {
            Skyview.server = server;
            SCANNERS.put(Level.OVERWORLD, new SurfaceScanner(Level.OVERWORLD));
        });
    }

    public static SurfaceScanner getScanner(ResourceKey<Level> dim) {
        return Skyview.SCANNERS.computeIfAbsent(
                dim,
                k -> new SurfaceScanner(dim)
        );
    }

    public static int getColorFromHeight(int height, boolean isWater, int minY, int maxY, int numColors) {
        int blocksPerBand = ((maxY - minY) / numColors);
        int band = (height - minY) / blocksPerBand;
        int value = (255 / numColors) * band;
        int waterValue = isWater ? value + 2 * band : value;
        return FastColor.ARGB32.color(255, waterValue, value, value);
    }

    public static void bake(int chunkX, int chunkZ, int[][] heightData, boolean[][] waterData, int minY, int maxY, int numColors) {
        ChunkPos pos = new ChunkPos(chunkX, chunkZ);
        DynamicTexture chunkTexture;
        if (map.containsKey(pos)) {
            ResourceLocation id = map.get(pos);
            chunkTexture = (DynamicTexture) Minecraft.getInstance().getTextureManager().getTexture(id);
        }
        else {
            chunkTexture = new DynamicTexture(16, 16, true);
        }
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
        if (!map.containsKey(pos)) {
            ResourceLocation textureId = Minecraft.getInstance().getTextureManager().register("skyview/map", chunkTexture);
            map.put(pos, textureId);
        }
//        LOGGER.info("baked chunk at %s".formatted(pos.toString()));
    }

    public static void scanChunk(ServerLevel level, int x1, int z1) {
        ResourceKey<Level> dim = level.dimension();
        ChunkScan data = Skyview.getScanner(dim).scanChunk(x1, z1);
        ChunkScanS2CPacket packet = new ChunkScanS2CPacket(x1, z1, data.height(), data.isWater());
        for (ServerPlayer player : PlayerLookup.world(level)) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    public static void scanChunk(ServerLevel level, int x1, int z1, int x2, int z2) {
        for (int x = Math.min(x1, x2); x < Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z < Math.max(z1, z2); z++) {
                scanChunk(level, x, z);
            }
        }
    }

    public static void scanChunk(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess, Commands.CommandSelection environment) {
        dispatcher.register(Commands.literal("scan_chunk")
                .then(Commands.argument("x1", IntegerArgumentType.integer())
                        .then(Commands.argument("z1", IntegerArgumentType.integer())
                                .executes(context -> {
                                    CompletableFuture.supplyAsync(() -> {
                                        long startTime = System.nanoTime();
                                        int x = IntegerArgumentType.getInteger(context, "x1");
                                        int z = IntegerArgumentType.getInteger(context, "z1");
                                        ServerLevel level = context.getSource().getLevel();
                                        scanChunk(level, x, z);
                                        long elapsedTime = System.nanoTime() - startTime;
                                        long millis = TimeUnit.NANOSECONDS.toMillis(elapsedTime);
                                        context.getSource().sendSuccess(() ->
                                                        Component.literal("Scanned chunk [%s,%s] in %sms".formatted( x, z, millis)),
                                                false
                                        );
                                        return null;
                                    });
                                    return 1;
                                })
                                .then(Commands.argument("x2", IntegerArgumentType.integer())
                                        .then(Commands.argument("z2", IntegerArgumentType.integer())
                                                .executes(context -> {
                                                    long startTime = System.nanoTime();
                                                    int x1 = IntegerArgumentType.getInteger(context, "x1");
                                                    int z1 = IntegerArgumentType.getInteger(context, "z1");
                                                    int x2 = IntegerArgumentType.getInteger(context, "x2");
                                                    int z2 = IntegerArgumentType.getInteger(context, "z2");
                                                    ServerLevel level = context.getSource().getLevel();
                                                    scanChunk(level, x1, z1, x2, z2);
                                                    long elapsedTime = System.nanoTime() - startTime;
                                                    long millis = TimeUnit.NANOSECONDS.toMillis(elapsedTime);
                                                    context.getSource().sendSuccess(() ->
                                                                    Component.literal("Scanned chunks [%s,%s] - [%s, %s] in %sms".formatted(x1, z1, x2, z2, millis)),
                                                            false
                                                    );
                                                    return 1;
                                                })))
                        )
                )
        );
    }
}
