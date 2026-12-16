package com.example.examplemod;

import com.example.examplemod.mixin.NoiseBasedChunkGeneratorAccessor;
import com.example.examplemod.mixin.NoiseChunkAccessor;
import com.google.common.base.Suppliers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.function.Supplier;

/**
 * Class for simulating terrain generation
 */
public class ChunkNoiseSimulator {
    public final ServerLevel level;
    public final RandomState randomState;
    public final NoiseGeneratorSettings generatorSettings;
    public final NoiseSettings noiseSettings;
    public BlockState defaultBlock;
    public BlockState defaultFluid;
    public Supplier<Aquifer.FluidPicker> globalFluidPicker;

    /**
     * Copy noise generator settings of the given level
     */
    public ChunkNoiseSimulator(ServerLevel level) {
        this.level = level;
        this.randomState = level.getChunkSource().randomState();
        NoiseBasedChunkGenerator gen = (NoiseBasedChunkGenerator)level.getChunkSource().getGenerator();
        NoiseGeneratorSettings genSettings = gen.generatorSettings().value();
        this.noiseSettings = gen.generatorSettings().value().noiseSettings().clampToHeightAccessor(this.level);
        boolean disableMobGen = true;
        boolean aquifersEnabled = true;
        boolean oreVeinsEnabled = false;
        this.defaultBlock = genSettings.defaultBlock();
        this.defaultFluid = genSettings.defaultFluid();
        this.globalFluidPicker = ((NoiseBasedChunkGeneratorAccessor)(Object) gen).skyview$globalFluidPicker();
        this.generatorSettings = new NoiseGeneratorSettings(
                this.noiseSettings,
                this.defaultBlock,
                this.defaultFluid,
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

    /**
     * Get noise at a given chunk position
     */
    public NoiseChunk createNoiseChunk(ChunkPos chunkPos) {
        int cellCountXZ = 16 / noiseSettings.getCellWidth();
        StructureManager structureManager = level.structureManager();

        return new NoiseChunk(
                cellCountXZ,
                this.randomState,
                chunkPos.getMinBlockX(),
                chunkPos.getMinBlockZ(),
                this.noiseSettings,
                Beardifier.forStructuresInChunk(structureManager, chunkPos),
                this.generatorSettings,
                this.globalFluidPicker.get(),
                Blender.empty()
        );
    }

    public DensityFunction getFinalDensityFunction(NoiseChunk noise) {
        // NoiseChunk wraps the final density function presumably to do caching and other stuff.
        // we go through NoiseChunk to get this wrapped function
        NoiseChunkAccessor noiseChunk = ((NoiseChunkAccessor) noise);
        DensityFunction finalDensity = randomState.router().finalDensity();
        return noiseChunk.skyview$wrap(finalDensity);
    }
}
