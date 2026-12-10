package com.example.examplemod;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public record ChunkScanS2CPacket(int chunkX, int chunkZ, ResourceKey<Level> dim, int[] height, boolean[] isWater, int minY, int maxY) implements CustomPacketPayload {
    public static final ResourceLocation CHUNK_SCAN_S2C_PAYLOAD_ID = ResourceLocation.fromNamespaceAndPath(Skyview.ID, "chunk_scan_s2c");
    public static final CustomPacketPayload.Type<ChunkScanS2CPacket> ID = new CustomPacketPayload.Type<>(CHUNK_SCAN_S2C_PAYLOAD_ID);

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

    public static final StreamCodec<ByteBuf, int[]> INT_ARR_STREAM_CODEC = new StreamCodec<>() {
        @Override
        public int[] decode(ByteBuf buf) {
            int size = ByteBufCodecs.VAR_INT.decode(buf);
            int[] arr = new int[size];
            for (int i = 0; i < size; i++) {
                arr[i] = ByteBufCodecs.VAR_INT.decode(buf);
            }
            return arr;
        }

        @Override
        public void encode(ByteBuf buf, int[] arr) {
            ByteBufCodecs.VAR_INT.encode(buf, arr.length);
            for (int num : arr) {
                ByteBufCodecs.VAR_INT.encode(buf, num);
            }
        }
    };

    public static final StreamCodec<ByteBuf, boolean[]> BOOL_ARR_STREAM_CODEC = new StreamCodec<>() {
        @Override
        public boolean[] decode(ByteBuf buf) {
            int size = ByteBufCodecs.VAR_INT.decode(buf);
            boolean[] arr = new boolean[size];
            for (int i = 0; i < size; i++) {
                arr[i] = ByteBufCodecs.BOOL.decode(buf);
            }
            return arr;
        }

        @Override
        public void encode(ByteBuf buf, boolean[] arr) {
            ByteBufCodecs.VAR_INT.encode(buf, arr.length);
            for (boolean val : arr) {
                ByteBufCodecs.BOOL.encode(buf, val);
            }
        }
    };

    public static final StreamCodec<ByteBuf, int[][]> INT_GRID_STREAM_CODEC = new StreamCodec<ByteBuf, int[][]>() {
        @Override
        public int[][] decode(ByteBuf buf) {
            // we expect the data array to always contain 256 entries
            int[][] arr = new int[16][16];
            for (int i = 0; i < 16; i++) {
                for (int j = 0; j < 16; j++) {
                    arr[i][j] = ByteBufCodecs.VAR_INT.decode(buf);
                }
            }
            return arr;
        }

        @Override
        public void encode(ByteBuf buf, int[][] arr) {
            for (int i = 0; i < 16; i++) {
                for (int j = 0; j < 16; j++) {
                    ByteBufCodecs.VAR_INT.encode(buf, arr[i][j]);
                }
            }
        }
    };

    public static final StreamCodec<ByteBuf, boolean[][]> BOOL_GRID_STREAM_CODEC = new StreamCodec<ByteBuf, boolean[][]>() {
        @Override
        public boolean[][] decode(ByteBuf buf) {
            boolean[][] arr = new boolean[16][16];
            for (int i = 0; i < 16; i++) {
                for (int j = 0; j < 16; j++) {
                    arr[i][j] = ByteBufCodecs.BOOL.decode(buf);
                }
            }
            return arr;
        }

        @Override
        public void encode(ByteBuf buf, boolean[][] arr) {
            for (int i = 0; i < 16; i++) {
                for (int j = 0; j < 16; j++) {
                    ByteBufCodecs.BOOL.encode(buf, arr[i][j]);
                }
            }
        }
    };

    public static final StreamCodec<ByteBuf, ChunkScanS2CPacket> CODEC = StreamCodec.of(
            (buf, packet) -> {
                VarInt.write(buf, packet.chunkX);
                VarInt.write(buf, packet.chunkZ);
                ResourceKey.streamCodec(Registries.DIMENSION).encode(buf, packet.dim);
                INT_ARR_STREAM_CODEC.encode(buf, packet.height);
                BOOL_ARR_STREAM_CODEC.encode(buf, packet.isWater);

                VarInt.write(buf, packet.minY);
                VarInt.write(buf, packet.maxY);
            },
            (buf) -> {
                return new ChunkScanS2CPacket(
                        VarInt.read(buf),
                        VarInt.read(buf),
                        ResourceKey.streamCodec(Registries.DIMENSION).decode(buf),
                        INT_ARR_STREAM_CODEC.decode(buf),
                        BOOL_ARR_STREAM_CODEC.decode(buf),
                        VarInt.read(buf),
                        VarInt.read(buf)
                );
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
