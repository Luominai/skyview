package com.example.examplemod;

import com.example.examplemod.mixin.NoiseChunkAccessor;
import com.example.examplemod.mixin.NoiseInterpolatorAccessor;
import com.example.examplemod.storage.ChunkScan;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;

public class ChunkScanner2 {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    public ServerLevel level;
    public ChunkNoiseSimulator sim;

    public ChunkScanner2(ServerLevel level) {
        this.level = level;
        this.sim = new ChunkNoiseSimulator(level);
    }

    /**
     * Scan a chunk, searching for transitions from air to non-air
     * Try to be dimension agnostic, so it shouldn't use specific noise functions like initial_density_without_jaggedness
     */
    public List<List<Integer>> scanChunk(int chunkX, int chunkZ) {
        ChunkPos chunkPos = new ChunkPos(chunkX, chunkZ);
        NoiseChunk noiseChunk = sim.createNoiseChunk(chunkPos);

        int cellWidth = ((NoiseChunkAccessor) noiseChunk).skyview$cellWidth();
        int cellHeight = ((NoiseChunkAccessor) noiseChunk).skyview$cellHeight();
        int minBlockX = QuartPos.toBlock(((NoiseChunkAccessor) noiseChunk).skyview$firstNoiseX());
        int minBlockZ = QuartPos.toBlock(((NoiseChunkAccessor) noiseChunk).skyview$firstNoiseZ());
        int minCellY = ((NoiseChunkAccessor) noiseChunk).skyview$cellNoiseMinY();
        // 256 array lists. 1 for each [x,z] coordinate
        List<List<Integer>> floors = new ArrayList<>(256);
        for (int i = 0; i < 256; i++) {
            floors.add(new ArrayList<>());
        }
        noiseChunk.initializeForFirstCellX();
        // final density gets wrapped in a NoiseInterpolator object. That object gets cast to a DensityFunction
        // we want the NoiseInterpolator object because that lets us read the 8 corners of the cell
        NoiseChunk.NoiseInterpolator finalDensity = (NoiseChunk.NoiseInterpolator) sim.getFinalDensityFunction(noiseChunk);

        // compress the 6 nested for loop and also make the loop iterate down by column instead of this mixed cell / block iteration
        for (int x = 0; x < 16; x++) {
            int cellIndexX = x / cellWidth;
            int cellX = x % cellWidth;
            if (cellX == 0) {
                noiseChunk.advanceCellX(cellIndexX);
            }

            for (int z = 0; z < 16; z++) {
                int cellIndexZ = z / cellWidth;
                int cellZ = z % cellWidth;

                BlockState oneAbove = AIR;
                BlockState twoAbove = AIR;
                for (int y = sim.level.getMaxBuildHeight(); y >= sim.level.getMinBuildHeight(); y--) {
                    int cellIndexY = (y - sim.level.getMinBuildHeight()) / cellHeight;
                    int cellY = y % cellHeight;
                    if (cellY == cellHeight - 1) {
                        noiseChunk.selectCellYZ(cellY, cellZ);
                    }

                    // if the cell is all solid blocks, we can skip it
                    if (isAllSolid(finalDensity)) {
                        continue;
                    }

                    // if the cell is all non-solid blocks, skip it
                    // we need to revisit this to account for aquifers, but for now lets skip it
                    if (isAllNonSolid(finalDensity)) {
                        continue;
                    }

                    // x and z only need to be updated once per column
                    if (y == sim.level.getMaxBuildHeight()) {
                        int blockX = minBlockX + cellIndexX * cellWidth + cellX;
                        double cellXPercent = (double)cellX / (double)cellWidth;
                        noiseChunk.updateForX(blockX, cellXPercent);

                        int blockZ = minBlockZ + cellIndexZ * cellWidth + cellZ;
                        double cellZPercent = (double)cellZ / (double)cellWidth;
                        noiseChunk.updateForZ(blockZ, cellZPercent);
                    }

                    int blockY = (minCellY + cellIndexY) * cellHeight + cellY;
                    double cellYPercent = (double)cellY / (double)cellHeight;
                    noiseChunk.updateForY(blockY, cellYPercent);

                    BlockState blockState = ((NoiseChunkAccessor)noiseChunk).skyview$getInterpolatedState();
                    if (blockState == null) {
                        blockState = sim.generatorSettings.defaultBlock();
                    }

                    // if there is a solid block, and we can stand on it, we count it as the floor
                    if (blockState == sim.defaultBlock && oneAbove != sim.defaultBlock && twoAbove != sim.defaultBlock) {
                        floors.get((x << 4) + z).add(y);
                    }
                    twoAbove = oneAbove;
                    oneAbove = blockState;
                }
            }
            if (cellX == cellWidth - 1) {
                noiseChunk.swapSlices();
            }
        }
        noiseChunk.stopInterpolation();
        return floors;
    }

    /**
     * Check the density at the corners of the noise chunk. If they are all positive, then the whole chunk is solid.
     * Assumes that the noise chunk has already been updated to the correct position
     */
    public static boolean isAllSolid(NoiseChunk.NoiseInterpolator finalDensity) {
        NoiseInterpolatorAccessor fd = (NoiseInterpolatorAccessor) finalDensity;
        return fd.skyview$noise000() > 0 && fd.skyview$noise010() > 0 &&
                fd.skyview$noise100() > 0 && fd.skyview$noise110() > 0 &&
                fd.skyview$noise001() > 0 && fd.skyview$noise101() > 0 &&
                fd.skyview$noise111() > 0 && fd.skyview$noise011() > 0;
    }

    public static boolean isAllNonSolid(NoiseChunk.NoiseInterpolator finalDensity) {
        NoiseInterpolatorAccessor fd = (NoiseInterpolatorAccessor) finalDensity;
        return fd.skyview$noise000() <= 0 && fd.skyview$noise010() <= 0 &&
                fd.skyview$noise100() <= 0 && fd.skyview$noise110() <= 0 &&
                fd.skyview$noise001() <= 0 && fd.skyview$noise101() <= 0 &&
                fd.skyview$noise111() <= 0 && fd.skyview$noise011() <= 0;
    }


}
