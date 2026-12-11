package com.example.examplemod;

import com.example.examplemod.mixin.NoiseChunkAccessor;
import com.example.examplemod.storage.ChunkScan;
import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.Arrays;
import java.util.function.IntPredicate;

public class ChunkScanner {
    private final ServerLevel level;
    private final RandomState randomState;
    private final NoiseGeneratorSettings generatorSettings;
    private final NoiseSettings noiseSettings;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    public ChunkScanner(ServerLevel level) {
        this.level = level;
        this.randomState = level.getChunkSource().randomState();
        NoiseBasedChunkGenerator gen = (NoiseBasedChunkGenerator)level.getChunkSource().getGenerator();
        NoiseGeneratorSettings genSettings = gen.generatorSettings().value();
        this.noiseSettings = gen.generatorSettings().value().noiseSettings().clampToHeightAccessor(this.level);
        // create a new NoiseGeneratorSettings object that disables ore veins because we don't need that info
        // ok so it turns out disabling aquifers the more important bit.
        // we're just stopping at the surface, so we're evaluating the aquifer function more often than the ore vein function
        // what if we used different presets for different parts of the chunk to speed things up
        boolean disableMobGen = true;
        boolean aquifersEnabled = true;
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

    public ChunkScan scanChunk(int chunkX, int chunkZ) {
//        return scanWithHeuristicAndWaterDepth(chunkX, chunkZ);
        return scanWithPreliminaryHeuristic(chunkX, chunkZ);
//        return scanChunkNoise(chunkX, chunkZ);
//        return scanChunkPreliminary(chunkX, chunkZ);
    }

    public ChunkScan scanWithHeuristicAndWaterDepth(int chunkX, int chunkZ) {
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
        ChunkScan data = new ChunkScan(new int[256], new boolean[256], level.getMinBuildHeight(), level.getMaxBuildHeight());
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

                // calculate the preliminary height at this cell and use that estimate to start cellIndexY at a lower number
                // we add 8 because the prelim height is usually 8 below the actual surface
                // even if 8 isn't enough, there is logic to iterate upwards instead of downwards
                // so in practice 32 seems to work really well. idk why
                int cellStartX = chunkPos.getMinBlockX() + (cellIndexX << 2);
                int cellStartZ = chunkPos.getMinBlockZ() + (cellIndexZ << 2);
                int prelim = noiseChunk.preliminarySurfaceLevel(
                        cellStartX, cellStartZ
                ) + 32;
                prelim = Math.min(prelim, noiseSettings.minY() + noiseSettings.height());

                // convert the height to a preliminary cellIndexY
                int prelimIndexY = prelim / cellHeight - minCellY;

                // first get the blockstate at the preliminary height
                noiseChunk.selectCellYZ(prelimIndexY, cellIndexZ);
                noiseChunk.updateForX(minBlockX + cellIndexX * cellWidth, 0);
                noiseChunk.updateForZ(minBlockZ + cellIndexZ * cellWidth, 0);
                noiseChunk.updateForY(prelim, (double) (cellHeight - 1) / cellHeight);
                BlockState sample = ((NoiseChunkAccessor) noiseChunk).skyview$getInterpolatedState();

                // variables controlling iterating through the cell
                // if it is air, we can keep going down looking for stone
                int cellIterationDirection = -1; // -1 means we iterate down. 1 means we iterate up
                BlockState[] skipOver = {AIR, WATER};
                int blockYAdjustment = 0;
                IntPredicate shouldContinue = (i) -> i >= 0;

                // if it is stone (null defaults to stone), we should iterate up instead looking for air
                // one issue is that if we find air, and it's above water, we won't know that the surface is water
                if (sample == STONE || sample == null) {
                    cellIterationDirection = 1;
                    skipOver = new BlockState[]{STONE};
                    blockYAdjustment = -1;
                    shouldContinue = (i) -> i < minCellY + cellCountY;
                }

                outsideCellLoop:
                for (int cellIndexY = prelimIndexY; shouldContinue.test(cellIndexY); cellIndexY+=cellIterationDirection) {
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

                            int startCellY = cellHeight - 1;
                            IntPredicate cellContinue = (i) -> i >= 0;

                            if (cellIterationDirection == 1) {
                                startCellY = 0;
                                cellContinue = (i) -> i < cellHeight;
                            }

                            outsideColLoop:
                            for (int cellY = startCellY; cellContinue.test(cellY); cellY+=cellIterationDirection) {
                                int blockY = (minCellY + cellIndexY) * cellHeight + cellY;
                                double cellYPercent = (double)cellY / (double)cellHeight;
                                noiseChunk.updateForY(blockY, cellYPercent);

                                BlockState blockState = ((NoiseChunkAccessor)noiseChunk).skyview$getInterpolatedState();
                                if (blockState == null) {
                                    blockState = this.generatorSettings.defaultBlock();
                                }

                                if (blockState == WATER) {
                                    data.setWater(blockX - minBlockX, blockZ - minBlockZ, true);
                                }

                                BlockState finalBlockState = blockState;
                                if (!Arrays.stream(skipOver).anyMatch((b) -> b == finalBlockState)) {
                                    heightsDiscovered += 1;
                                    seen[blockX - minBlockX][blockZ - minBlockZ] = true;
                                    data.setHeight(blockX - minBlockX, blockZ - minBlockZ, blockY + blockYAdjustment);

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
        return data;
    }

    // general case: prelim + buffer is above the actual surface -> simply iterate down
    // edge case 1: prelim + buffer is at air below the actual surface -> Can't really do much here other than increase the buffer
    // edge case 2: prelim + buffer is at stone below actual surface -> iterate up till you reach air
    // edge case 3: prelim + buffer is at stone below water -> iterate up until you reach air, but mark the position as water
    // edge case 4: prelim + buffer is at water below ocean -> height is equal to sea level. mark as water
    // edge case 5: prelim + buffer is at water in an underground aquifer -> like case 1, we can't do much if the actual surface is above us
    public ChunkScan scanWithPreliminaryHeuristic(int chunkX, int chunkZ) {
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
        ChunkScan data = new ChunkScan(new int[256], new boolean[256], level.getMinBuildHeight(), level.getMaxBuildHeight());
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

                // calculate the preliminary height at this cell and use that estimate to start cellIndexY at a lower number
                // we add 8 because the prelim height is usually 8 below the actual surface
                // even if 8 isn't enough, there is logic to iterate upwards instead of downwards
                // so in practice 32 seems to work really well. idk why
                int cellStartX = chunkPos.getMinBlockX() + (cellIndexX << 2);
                int cellStartZ = chunkPos.getMinBlockZ() + (cellIndexZ << 2);
                int prelim = noiseChunk.preliminarySurfaceLevel(
                        cellStartX, cellStartZ
                ) + 32;
                prelim = Math.min(prelim, noiseSettings.minY() + noiseSettings.height());

                // convert the height to a preliminary cellIndexY
                int prelimIndexY = prelim / cellHeight - minCellY;

                // first get the blockstate at the preliminary height
                noiseChunk.selectCellYZ(prelimIndexY, cellIndexZ);
                noiseChunk.updateForX(minBlockX + cellIndexX * cellWidth, 0);
                noiseChunk.updateForZ(minBlockZ + cellIndexZ * cellWidth, 0);
                noiseChunk.updateForY(prelim, (double) (cellHeight - 1) / cellHeight);
                BlockState sample = ((NoiseChunkAccessor) noiseChunk).skyview$getInterpolatedState();

                // variables controlling iterating through the cell
                // if it is air, we can keep going down looking for stone
                int cellIterationDirection = -1; // -1 means we iterate down. 1 means we iterate up
                BlockState[] skipOver = {AIR};
                int blockYAdjustment = 0;
                IntPredicate shouldContinue = (i) -> i >= 0;

                // if it is stone (null defaults to stone), we should iterate up instead looking for air
                // one issue is that if we find air, and it's above water, we won't know that the surface is water
                if (sample == STONE || sample == null) {
                    cellIterationDirection = 1;
                    skipOver = new BlockState[]{STONE, WATER};
                    blockYAdjustment = -1;
                    shouldContinue = (i) -> i < minCellY + cellCountY;
                }

                // if it is water, we are either in an aquifer, or a river/ocean
                // we can start our cell at the higher of prelim and sea level, which should catch if we're under a river / ocean
                if (sample == WATER) {
                    prelimIndexY = Math.max(62 / cellHeight - minCellY, prelimIndexY);
                }

                outsideCellLoop:
                for (int cellIndexY = prelimIndexY; shouldContinue.test(cellIndexY); cellIndexY+=cellIterationDirection) {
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

                            int startCellY = cellHeight - 1;
                            IntPredicate cellContinue = (i) -> i >= 0;

                            if (cellIterationDirection == 1) {
                                startCellY = 0;
                                cellContinue = (i) -> i < cellHeight;
                            }

                            boolean isSubmerged = false;

                            outsideColLoop:
                            for (int cellY = startCellY; cellContinue.test(cellY); cellY+=cellIterationDirection) {
                                int blockY = (minCellY + cellIndexY) * cellHeight + cellY;
                                double cellYPercent = (double)cellY / (double)cellHeight;
                                noiseChunk.updateForY(blockY, cellYPercent);

                                BlockState blockState = ((NoiseChunkAccessor)noiseChunk).skyview$getInterpolatedState();
                                if (blockState == null) {
                                    blockState = this.generatorSettings.defaultBlock();
                                }

                                if (cellIterationDirection == 1 && blockState == WATER) {
                                    isSubmerged = true;
                                }

                                BlockState finalBlockState = blockState;
                                if (!Arrays.stream(skipOver).anyMatch((b) -> b == finalBlockState)) {
                                    heightsDiscovered += 1;
                                    seen[blockX - minBlockX][blockZ - minBlockZ] = true;
                                    data.setHeight(blockX - minBlockX, blockZ - minBlockZ, blockY + blockYAdjustment);

                                    if (blockState == WATER || isSubmerged) {
                                        data.setWater(blockX - minBlockX, blockZ - minBlockZ, true);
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
        return data;
    }

    public ChunkScan scanChunkPreliminary(int chunkX, int chunkZ) {
        ChunkPos chunkPos = new ChunkPos(chunkX, chunkZ);
        NoiseChunk noiseChunk = createNoiseChunk(chunkPos);
        int minBlockX = QuartPos.toBlock(((NoiseChunkAccessor) noiseChunk).skyview$firstNoiseX());
        int minBlockZ = QuartPos.toBlock(((NoiseChunkAccessor) noiseChunk).skyview$firstNoiseZ());
        ChunkScan data = new ChunkScan(new int[256], new boolean[256], level.getMinBuildHeight(), level.getMaxBuildHeight());

        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                data.setHeight(i, j, noiseChunk.preliminarySurfaceLevel(i + minBlockX, j + minBlockZ));
            }
        }
        return data;
    }

    // https://minecraft.wiki/w/Cave
    // MC wiki says noise caves are generated with the base terrain.
    // we could extend this code to mark noise caves
    // We could replace calls to getInterpolatedState with calls to NoiseRouter.finalDensity().
    // That would mean we don't have to evaluate a block state or run the aquifer and ore vein functions (though we already disable them)
    // if the density is greater than 0, then the block is solid
    // we could also reduce the search space. Currently we start from maxY, which is at y=320.
    // this is far above the height of most terrain, which is like in the 60 - 100 range
    // NoiseChunk.preliminarySurface gets the y-level a couple blocks beneath the surface at an (x,z)
    // we could start the search at some amount above the preliminary surface, potentially skipping a ton of blocks
    // the preliminary surface optimization might be mandatory if we hope to scan noise caves, cause that's gonna be expensive
    // this is assuming preliminarySurface does cheaper computation than getInterpolatedState (which is probably true)
    // cause preliminarySurface still iterates through the entire y range
    // no actually, preliminarySurface is stepping by cell height, making it much cheaper anyways
    // actual surface is usually 8 blocks above preliminary surface https://gist.github.com/jacobsjo/0ce1f9d02e5c3e490e228ac5ad810482
    // but worldgen mods might increase jaggedness and mess up that heuristic
    public ChunkScan scanChunkNoise(int chunkX, int chunkZ) {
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
        ChunkScan data = new ChunkScan(new int[256], new boolean[256], level.getMinBuildHeight(), level.getMaxBuildHeight());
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
                                    data.setHeight(blockX - minBlockX, blockZ - minBlockZ, blockY);

                                    if (blockState == WATER) {
                                        data.setWater(blockX - minBlockX, blockZ - minBlockZ, true);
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
        return data;
    }
}
