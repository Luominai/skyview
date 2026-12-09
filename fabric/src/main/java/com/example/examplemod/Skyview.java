package com.example.examplemod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ReportedNbtException;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class Skyview implements ModInitializer {
    public static final String ID = "skyview";
    public static final Logger LOGGER = LoggerFactory.getLogger(ID);
    public static final Map<ResourceKey<Level>, ChunkScanner> SCANNERS = new HashMap<>();
    public static MinecraftServer server;

    @Override
    public void onInitialize() {
        
        // This method is invoked by the Fabric mod loader when it is ready
        // to load your mod. You can access Fabric and Common code in this
        // project.

        // Use Fabric to bootstrap the Common mod.
        CommandRegistrationCallback.EVENT.register(Skyview::scanChunk);
        PayloadTypeRegistry.playS2C().register(ChunkScanS2CPacket.ID, ChunkScanS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ChunkScanC2SPacket.ID, ChunkScanC2SPacket.CODEC);

        // when a client asks for a scan of a chunk
        ServerPlayNetworking.registerGlobalReceiver(ChunkScanC2SPacket.ID, ((payload, context) -> {
            // perform the scan asynchronously to not block the main thread
            CompletableFuture.supplyAsync(() -> {
                // get the right scanner
                ServerLevel level = server.getLevel(payload.dim());
                ChunkScanner scanner = getScanner(level);

                // perform the scan
                ChunkScan data = scanner.scanChunk(payload.chunkX(), payload.chunkZ());

                // save the data to disk if this is a dedicated server
                if (server.isDedicatedServer()) {
                    Path folder = SkyviewFileUtils.getFolder(server, payload.dim());
                    try {
                        Files.createDirectories(folder);
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                    SkyviewFileUtils.saveChunkData(data, folder);
                }

                // reply to the client
                ChunkScanS2CPacket packet = new ChunkScanS2CPacket(payload.chunkX(), payload.chunkZ(), payload.dim(), data.height(), data.isWater(), data.minY(), data.maxY());
                ServerPlayNetworking.send(context.player(), packet);
                return null;
            });
        }));
        ServerLifecycleEvents.SERVER_STARTED.register((server) -> {
            Skyview.server = server;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register((server) -> {
            Skyview.server = null;
        });
        ServerWorldEvents.LOAD.register((server, level) -> {
            ResourceKey<Level> dim = level.dimension();
            SCANNERS.put(dim, new ChunkScanner(level));
        });
    }

    public static ChunkScanner getScanner(ServerLevel level) {
        return Skyview.SCANNERS.computeIfAbsent(
                level.dimension(),
                k -> new ChunkScanner(level)
        );
    }

    public static void scanChunk(ServerLevel level, int x1, int z1) {
        ChunkScan data = Skyview.getScanner(level).scanChunk(x1, z1);
//        ChunkScan data = Skyview.getScanner(level).scanWithPreliminaryHeuristic(x1, z1);
        ChunkScanS2CPacket packet = new ChunkScanS2CPacket(x1, z1, level.dimension(), data.height(), data.isWater(), data.minY(), data.maxY());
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
