package com.example.examplemod;

import com.example.examplemod.mixin.NoiseChunkAccessor;
import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;

public class ChunkScanner {
    public static final boolean DEBUG = false;

    private final ServerLevel level;
    private final RandomState randomState;
    private final NoiseGeneratorSettings generatorSettings;
    private final NoiseSettings noiseSettings;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    public ChunkScanner(ResourceKey<Level> dim) {
        this.level = Skyview.server.getLevel(dim);
        this.randomState = level.getChunkSource().randomState();
        NoiseBasedChunkGenerator gen = (NoiseBasedChunkGenerator)level.getChunkSource().getGenerator();
        NoiseGeneratorSettings genSettings = gen.generatorSettings().value();
        this.noiseSettings = gen.generatorSettings().value().noiseSettings().clampToHeightAccessor(this.level);
        // create a new NoiseGeneratorSettings object that disables ore veins because we don't need that info
        // ok so it turns out disabling aquifers the more important bit.
        // we're just stopping at the surface, so we're evaluating the aquifer function more often than the ore vein function
        // what if we used different presets for different parts of the chunk to speed things up
        boolean disableMobGen = true;
        boolean aquifersEnabled = false;
        boolean oreVeinsEnabled = false;
        this.generatorSettings = new NoiseGeneratorSettings(
                this.noiseSettings,
                STONE,
                WATER,
                genSettings.noiseRouter(),
                genSettings.surfaceRule(),
                genSettings.spawnTarget(),
                genSettings.seaLevel(),
                disableMobGen,
                aquifersEnabled,
                oreVeinsEnabled,
                false
        );
    }

    private static Aquifer.FluidPicker createFluidPicker(NoiseGeneratorSettings settings) {
        Aquifer.FluidStatus fluidStatus = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
        int i = settings.seaLevel();
        Aquifer.FluidStatus fluidStatus2 = new Aquifer.FluidStatus(i, settings.defaultFluid());
        Aquifer.FluidStatus fluidStatus3 = new Aquifer.FluidStatus(DimensionType.MIN_Y * 2, Blocks.AIR.defaultBlockState());
        return (j, k, l) -> k < Math.min(-54, i) ? fluidStatus : fluidStatus2;
    }

    public NoiseChunk createNoiseChunk(ChunkPos chunkPos) {
        int cellCountXZ = 16 / noiseSettings.getCellWidth();
        Supplier<Aquifer.FluidPicker> globalFluidPicker = Suppliers.memoize(() -> createFluidPicker(this.generatorSettings));
        StructureManager structureManager = level.structureManager();

        return new NoiseChunk(
                cellCountXZ,
                randomState,
                chunkPos.getMinBlockX(),
                chunkPos.getMinBlockZ(),
                noiseSettings,
                Beardifier.forStructuresInChunk(structureManager, chunkPos),
                generatorSettings,
                globalFluidPicker.get(),
                Blender.empty()
        );
    }

    // https://minecraft.wiki/w/Cave
    // MC wiki says noise caves are generated with the base terrain.
    // we could extend this code to mark noise caves
    public ChunkScan scanChunk(int chunkX, int chunkZ) {
        ChunkPos chunkPos = new ChunkPos(chunkX, chunkZ);
        NoiseChunk noiseChunk = createNoiseChunk(chunkPos);

        int cellCountX = ((NoiseChunkAccessor) noiseChunk).skyview$cellCountXZ();;
        int cellCountZ = ((NoiseChunkAccessor) noiseChunk).skyview$cellCountXZ();;
        int cellCountY = ((NoiseChunkAccessor) noiseChunk).skyview$cellCountY();
        int cellWidth = ((NoiseChunkAccessor) noiseChunk).skyview$cellWidth();
        int cellHeight = ((NoiseChunkAccessor) noiseChunk).skyview$cellHeight();
        int minBlockX = QuartPos.toBlock(((NoiseChunkAccessor) noiseChunk).skyview$firstNoiseX());
        int minBlockZ = QuartPos.toBlock(((NoiseChunkAccessor) noiseChunk).skyview$firstNoiseZ());
        int minCellY = ((NoiseChunkAccessor) noiseChunk).skyview$cellNoiseMinY();
        ChunkScan data = new ChunkScan(chunkX, chunkZ, new int[16][16], new boolean[16][16]);
        boolean[][] seen = new boolean[16][16]; // values defaults to false
        noiseChunk.initializeForFirstCellX();

        for (int cellIndexX = 0; cellIndexX < cellCountX; cellIndexX++) {
            // creates a slice of noice for the cells at the current x index
            // swap slices is called after the inner loops finish. It's probably important
            // because without it, the noise is very jagged
            noiseChunk.advanceCellX(cellIndexX);

            for (int cellIndexZ = 0; cellIndexZ < cellCountZ; cellIndexZ++) {
                // init a counter for this vertical stack of cells.
                // when this counter reaches 16, the surface is fully discovered
                int heightsDiscovered = 0;

                outsideCellLoop:
                for (int cellIndexY = cellCountY - 1; cellIndexY >= 0; cellIndexY--) {
                    noiseChunk.selectCellYZ(cellIndexY, cellIndexZ);

                    for (int cellX = 0; cellX < cellWidth; cellX++) {
                        int blockX = minBlockX + cellIndexX * cellWidth + cellX;
                        double cellXPercent = (double)cellX / (double)cellWidth;
                        noiseChunk.updateForX(blockX, cellXPercent);

                        for (int cellZ = 0; cellZ < cellWidth; cellZ++) {
                            int blockZ = minBlockZ + cellIndexZ * cellWidth + cellZ;
                            double cellZPercent = (double)cellZ / (double)cellWidth;
                            noiseChunk.updateForZ(blockZ, cellZPercent);

                            // within this chunk, track the [x, z] for which a y value has been found
                            // this is so we can skip over those [x, z] values as we scan
                            if (seen[blockX - minBlockX][blockZ - minBlockZ]) {
                                continue;
                            }

                            outsideColLoop:
                            for (int cellY = cellHeight - 1; cellY >= 0; cellY--) {
                                int blockY = (minCellY + cellIndexY) * cellHeight + cellY;
                                double cellYPercent = (double)cellY / (double)cellHeight;
                                noiseChunk.updateForY(blockY, cellYPercent);

                                BlockState blockState = ((NoiseChunkAccessor)noiseChunk).skyview$getInterpolatedState();
                                if (blockState == null) {
                                    blockState = this.generatorSettings.defaultBlock();
                                }

                                if (blockState != AIR) {
                                    heightsDiscovered += 1;
                                    seen[blockX - minBlockX][blockZ - minBlockZ] = true;
                                    data.height()[blockX - minBlockX][blockZ - minBlockZ] = blockY;

                                    if (blockState == WATER) {
                                        data.isWater()[blockX - minBlockX][blockZ - minBlockZ] = true;
                                    }

                                    // if this was the last [x, z] we needed, stop the cell loop
                                    if (heightsDiscovered == 16) {
                                        break outsideCellLoop;
                                    }
                                    // otherwise, stay within the cell, but change the [x, z]
                                    else {
                                        break outsideColLoop;
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // forgot about this. This has something to do with interpolation
            // important for making the map not look like ass
            noiseChunk.swapSlices();
        }

        // just gonna call this for parity with the actual code. probably stops a memory leak? Maybe idk
        noiseChunk.stopInterpolation();

        if (DEBUG) {
            for (int[] row : data.height()) {
                String a = "";
                for (int val : row) {
                    a += val;
                    a += " ";
                }
                Skyview.LOGGER.info(a);
            }
        }
        return data;
    }
}
