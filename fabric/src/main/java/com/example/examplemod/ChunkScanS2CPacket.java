package com.example.examplemod;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import java.util.Arrays;
import java.util.stream.IntStream;

public record ChunkScanS2CPacket(int chunkX, int chunkZ, int[] data) implements CustomPacketPayload {
    public static final ResourceLocation CHUNK_SCAN_PAYLOAD_ID = ResourceLocation.fromNamespaceAndPath(Skyview.ID, "chunk_scan");
    public static final CustomPacketPayload.Type<ChunkScanS2CPacket> ID = new CustomPacketPayload.Type<>(CHUNK_SCAN_PAYLOAD_ID);

//    https://docs.neoforged.net/docs/networking/streamcodecs/
    // When constructing a stream codec, B should be the least-specific buffer type.
    // For example, a Identifier is sent as a string.
    // As strings are supported by a regular ByteBuf, its type should be StreamCodec<ByteBuf, Identifier>

    // Stream codecs can read and write objects via StreamCodec#composite.
    // Each composite stream codec defines a list of stream codecs and getters which are read/written in the order they are provided.
    // composite has overloads up to twelve parameters.
    // Every two parameters in a composite represents the stream codec used to read/write the field and a getter to get the field to encode from the object.
    // The final parameter is a function to create a new instance of the object when decoding.

    // VAR_INT and VAR_LONG are stream codecs where the value is encoded to be as small as possible.
    // https://gist.github.com/Drullkus/1bca3f2d7f048b1fe03be97c28f87910 explains the xmap



    public static final StreamCodec<ByteBuf, int[]> INT_ARRAY_STREAM_CODEC = new StreamCodec<ByteBuf, int[]>() {
        @Override
        public int[] decode(ByteBuf buf) {
            // we expect the data array to always contain 256 entries
            int[] arr = new int[256];
            String out = "";
            for (int i = 0; i < 256; i++) {
                arr[i] = ByteBufCodecs.VAR_INT.decode(buf);
                out += arr[i];
                out += " ";
                if (i % 16 == 15) {
                    Skyview.LOGGER.info(out);
                    out = "";
                }
            }
            return arr;
        }

        @Override
        public void encode(ByteBuf buf, int[] arr) {
            String out = "";
            for (int i = 0; i < 256; i++) {
                ByteBufCodecs.VAR_INT.encode(buf, arr[i]);
                out += arr[i];
                out += " ";
                if (i % 16 == 15) {
                    Skyview.LOGGER.info(out);
                    out = "";
                }
            }
        }
    };

    public static final StreamCodec<ByteBuf, ChunkScanS2CPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ChunkScanS2CPacket::chunkX,
            ByteBufCodecs.VAR_INT, ChunkScanS2CPacket::chunkZ,
            INT_ARRAY_STREAM_CODEC, ChunkScanS2CPacket::data,
            ChunkScanS2CPacket::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
