package com.example.examplemod;

import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;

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

    private static Aquifer.FluidPicker createFluidPicker(NoiseGeneratorSettings settings) {
        Aquifer.FluidStatus fluidStatus = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
        int i = settings.seaLevel();
        Aquifer.FluidStatus fluidStatus2 = new Aquifer.FluidStatus(i, settings.defaultFluid());
        Aquifer.FluidStatus fluidStatus3 = new Aquifer.FluidStatus(DimensionType.MIN_Y * 2, Blocks.AIR.defaultBlockState());
        return (j, k, l) -> k < Math.min(-54, i) ? fluidStatus : fluidStatus2;
    }

    /**
     * Get noise at a given chunk position
     */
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
}
