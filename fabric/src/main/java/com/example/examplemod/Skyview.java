package com.example.examplemod;

import com.mojang.authlib.minecraft.client.MinecraftClient;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.concurrent.TimeUnit;

public class Skyview implements ModInitializer {
    public static final String ID = "skyview";
    public static final KeyMapping OPEN_MAP = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.skyview.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, "category.skyview"));
    public static final Logger LOGGER = LoggerFactory.getLogger(ID);

    public record MiniChunk(int[] height, ResourceLocation[] biomeId) {};
    public static HashMap<ChunkPos, MiniChunk> chunks = new HashMap<ChunkPos, MiniChunk>();
    public static HashMap<ChunkPos, ResourceLocation> map = new HashMap<ChunkPos, ResourceLocation>();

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
        CommandRegistrationCallback.EVENT.register(Skyview::scanBlock);
        CommandRegistrationCallback.EVENT.register(Skyview::scanChunk);
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            ChunkPos pos = chunk.getPos();
            int[] height = new int[256];
            int count = 0;
            for (int i = pos.getMinBlockX(); i <= pos.getMaxBlockX(); i++) {
                for (int j = pos.getMinBlockZ(); j <= pos.getMaxBlockZ(); j++) {
                    int surface = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, i, j);
                    height[count] = surface;
                    count++;
                }
            }
            ChunkScanS2CPacket packet = new ChunkScanS2CPacket(pos.x, pos.z, height);
            for (ServerPlayer player : level.players()) {
                ServerPlayNetworking.send(player, packet);
            }
        });

        PayloadTypeRegistry.playS2C().register(ChunkScanS2CPacket.ID, ChunkScanS2CPacket.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(ChunkScanS2CPacket.ID, (payload, context) -> {
            int minY = context.client().level.getMinBuildHeight();
            int maxY = context.client().level.getMaxBuildHeight();
            bake(payload.chunkX(), payload.chunkZ(), payload.data(), minY, maxY, 32);
        });
    }

    public static int getColorFromHeight(int height, int minY, int maxY, int numColors) {
        int blocksPerBand = ((maxY - minY) / numColors);
        int band = (height - minY) / blocksPerBand;
        int value = (255 / numColors) * band;
        return FastColor.ARGB32.color(255, value, value, value);
    }

    public static void bake(int chunkX, int chunkZ, int[] heightData, int minY, int maxY, int numColors) {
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
                int height = heightData[x * 16 + z];
                assert chunkTexture.getPixels() != null;
                int color = getColorFromHeight(height, minY, maxY, numColors);
                assert pixels != null;
                if (z > 0) {
                    if (prevColor != color) {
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
        LOGGER.info("baked chunk at %s".formatted(pos.toString()));
    }

    public static void bake(LevelChunk chunk, int numColors) {
        DynamicTexture chunkTexture;
        if (map.containsKey(chunk.getPos())) {
            ResourceLocation id = map.get(chunk.getPos());
            chunkTexture = (DynamicTexture) Minecraft.getInstance().getTextureManager().getTexture(id);
        }
        else {
            chunkTexture = new DynamicTexture(16, 16, true);
        }
        NativeImage pixels = chunkTexture.getPixels();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int height = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                assert chunkTexture.getPixels() != null;
                int color = getColorFromHeight(height, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight(), numColors);
                if (z > 0) {
                    int prevHeight = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z - 1);
                    int prevColor = getColorFromHeight(prevHeight, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight(), numColors);
                    if (prevColor != color) {
                        if (height > prevHeight) {
                            color = 0xFFDDDDDD;
                        }
                        else {
                            color = 0xFFBBBBBB;
                        }
                    }
                }
                assert pixels != null;
                pixels.setPixelRGBA(x, z, color);
            }
        }
        chunkTexture.upload();
        if (!map.containsKey(chunk.getPos())) {
            ResourceLocation textureId = Minecraft.getInstance().getTextureManager().register("skyview/map", chunkTexture);
            map.put(chunk.getPos(), textureId);
        }
        LOGGER.info("baked chunk at %s".formatted(chunk.getPos().toString()));
    }

    public static void scanChunk(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess, Commands.CommandSelection environment) {
        dispatcher.register(Commands.literal("scan_chunk")
                .then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                .executes(context -> {
                                    long startTime = System.nanoTime();
                                    int x = IntegerArgumentType.getInteger(context, "x");
                                    int z = IntegerArgumentType.getInteger(context, "z");
                                    ServerLevel level = context.getSource().getLevel();

                                    ChunkGenerator generator = level.getChunkSource().getGenerator();
                                    BiomeSource biomeSource = generator.getBiomeSource();
                                    RandomState randomState = level.getChunkSource().randomState();
                                    level.getChunkSource().getChunk(x, z, false);

                                    MiniChunk a = new MiniChunk(new int[256], new ResourceLocation[256]);
                                    ChunkPos pos = new ChunkPos(x, z);

                                    int count = 0;
                                    for (int i = pos.getMinBlockX(); i <= pos.getMaxBlockX(); i++) {
                                        String out = "";
                                        for (int j = pos.getMinBlockZ(); j <= pos.getMaxBlockZ(); j++) {
                                            int surface = generator.getFirstFreeHeight(i,j, Heightmap.Types.WORLD_SURFACE, level, randomState);
                                            Holder<Biome> biomeHolder = biomeSource.getNoiseBiome(
                                                    QuartPos.fromBlock(i),
                                                    QuartPos.fromBlock(surface),
                                                    QuartPos.fromBlock(j),
                                                    randomState.sampler()
                                            );
                                            Registry<Biome> biomeRegistry = level.registryAccess().registryOrThrow(Registries.BIOME);
                                            ResourceLocation biomeId = biomeRegistry.getKey(biomeHolder.value());
                                            a.height[count] = surface;
                                            a.biomeId[count] = biomeId;
                                            out += a.height[count];
                                            out += " ";
                                            count++;
                                        }
                                        context.getSource().sendSystemMessage(Component.literal(out));
                                    }
                                    chunks.put(pos, a);
                                    ChunkScanS2CPacket packet = new ChunkScanS2CPacket(x, z, a.height);
                                    for (ServerPlayer player : level.players()) {
                                        ServerPlayNetworking.send(player, packet);
                                    }
                                    long elapsedTime = System.nanoTime() - startTime;
                                    long millis = TimeUnit.NANOSECONDS.toMillis(elapsedTime);
                                    context.getSource().sendSuccess(() ->
                                                    Component.literal("Scanned chunk [%s,%s] in %sms".formatted( x, z, millis)),
                                            false
                                    );
                                    return 1;
                                })
                        )
                )
        );
    }

    public static void scanBlock(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess, Commands.CommandSelection environment) {
        dispatcher.register(Commands.literal("scan_block")
                .then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                .executes(context -> {
                                    int x = IntegerArgumentType.getInteger(context, "x");
                                    int z = IntegerArgumentType.getInteger(context, "z");
                                    ServerLevel level = context.getSource().getLevel();

                                    ChunkGenerator generator = level.getChunkSource().getGenerator();
                                    BiomeSource biomeSource = generator.getBiomeSource();
                                    RandomState randomState = level.getChunkSource().randomState();
                                    int surface = generator.getBaseHeight(x,z, Heightmap.Types.WORLD_SURFACE, level, randomState);
                                    Holder<Biome> biomeHolder = biomeSource.getNoiseBiome(
                                            QuartPos.fromBlock(x),
                                            QuartPos.fromBlock(surface),
                                            QuartPos.fromBlock(z),
                                            randomState.sampler()
                                    );
                                    Registry<Biome> biomeRegistry = level.registryAccess().registryOrThrow(Registries.BIOME);
                                    ResourceLocation biomeId = biomeRegistry.getKey(biomeHolder.value());

                                    context.getSource().sendSuccess(() ->
                                                    Component.literal("[%s,%s,%s]: %s".formatted( x, surface - 1, z, biomeId )),
                                            false
                                    );
                                    return 1;
                                })
                        )
                )
        );
    }
}
