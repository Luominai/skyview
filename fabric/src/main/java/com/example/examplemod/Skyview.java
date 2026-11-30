package com.example.examplemod;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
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

import java.util.HashMap;

public class Skyview implements ModInitializer {
    public HashMap<ChunkPos, LevelChunk> chunks = new HashMap<ChunkPos, LevelChunk>();
    public KeyMapping OPEN_MAP = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.skyview.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, "category.skyview"));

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
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
//            ChunkPos pos = chunk.getPos();
//            chunks.put(pos, chunk);
////            https://minecraft.wiki/w/Java_Edition_protocol/Chunk_format#Chunks_columns_and_Chunk_sections
//            LevelChunkSection[] sections = chunk.getSections();
//            LevelChunkSection a = sections[0];
////            https://minecraft.wiki/w/Java_Edition_protocol/Chunk_format#Global_palettes
////            https://minecraft.wiki/w/Java_Edition_protocol/Chunk_format#Local_palettes
////            https://minecraft.wiki/w/Java_Edition_protocol/Chunk_format#Paletted_Container_structure
//            PalettedContainer<BlockState> states = a.getStates();
//            states.getAll((blockState)-> {
//                return;
//            });

        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("test_command")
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
        });

    }

    // reads info from ungenerated chunks
    public void scanChunk(ServerLevel level, int chunkX, int chunkZ) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        BiomeSource biomeSource = generator.getBiomeSource();
        RandomState randomState = level.getChunkSource().randomState();
        ChunkPos pos = new ChunkPos(chunkX, chunkZ);

        for (int x = pos.getMinBlockX(); x < pos.getMaxBlockX(); x++) {
            for (int z = pos.getMinBlockZ(); z < pos.getMaxBlockZ(); z++) {
                int height = generator.getFirstOccupiedHeight(x,z, Heightmap.Types.WORLD_SURFACE, level, randomState);
                Biome biome = biomeSource.getNoiseBiome(
                        QuartPos.fromBlock(x),
                        QuartPos.fromBlock(height),
                        QuartPos.fromBlock(z),
                        randomState.sampler()
                ).value();
            }
        }
    }

    public void scanArea(ServerLevel level, ColumnPos p1, ColumnPos p2) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        BiomeSource biomeSource = generator.getBiomeSource();
        RandomState randomState = level.getChunkSource().randomState();

        int minX = Math.min(p1.x(), p2.x());
        int maxX = Math.max(p1.x(), p2.x());
        int minZ = Math.min(p1.z(), p2.z());
        int maxZ = Math.max(p1.z(), p2.z());

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                int height = generator.getFirstOccupiedHeight(x,z, Heightmap.Types.WORLD_SURFACE, level, randomState);
                Biome biome = biomeSource.getNoiseBiome(
                        QuartPos.fromBlock(x),
                        QuartPos.fromBlock(height),
                        QuartPos.fromBlock(z),
                        randomState.sampler()
                ).value();
            }
        }
    }

    public void scanBlock(ServerLevel level, int x, int z) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        BiomeSource biomeSource = generator.getBiomeSource();
        RandomState randomState = level.getChunkSource().randomState();
        int height = generator.getFirstOccupiedHeight(x,z, Heightmap.Types.WORLD_SURFACE, level, randomState);
        Biome biome = biomeSource.getNoiseBiome(
                QuartPos.fromBlock(x),
                QuartPos.fromBlock(height),
                QuartPos.fromBlock(z),
                randomState.sampler()
        ).value();
    }
}
