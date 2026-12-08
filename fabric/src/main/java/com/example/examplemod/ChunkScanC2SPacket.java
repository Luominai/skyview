package com.example.examplemod;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public record ChunkScanC2SPacket(int chunkX, int chunkZ, ResourceKey<Level> dim) implements CustomPacketPayload {
    public static final ResourceLocation CHUNK_SCAN_C2S_PAYLOAD_ID = ResourceLocation.fromNamespaceAndPath(Skyview.ID, "chunk_scan_c2s");
    public static final CustomPacketPayload.Type<ChunkScanC2SPacket> ID = new CustomPacketPayload.Type<>(CHUNK_SCAN_C2S_PAYLOAD_ID);
    public static final StreamCodec<ByteBuf, ChunkScanC2SPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ChunkScanC2SPacket::chunkX,
            ByteBufCodecs.VAR_INT, ChunkScanC2SPacket::chunkZ,
            ResourceKey.streamCodec(Registries.DIMENSION), ChunkScanC2SPacket::dim,
            ChunkScanC2SPacket::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
