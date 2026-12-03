package com.example.examplemod;

import com.example.examplemod.mixin.NoiseChunkAccessor;
import com.google.common.base.Suppliers;
import com.google.common.collect.Sets;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

public class PseudoChunkGen  {

    // noiseSettings = context.lookup(Registries.NOISE_SETTINGS)
    // Bootstrap.noiseSettings.getOrThrow(NoiseGeneratorSettings.OVERWORLD);
    // NoiseGeneratorSettings can be obtained from a ServerLevel
    private final ServerLevel level;
    private final Holder<NoiseGeneratorSettings> settings;
    private final Supplier<Aquifer.FluidPicker> globalFluidPicker;
    private final BiomeSource biomeSource;
    private final Supplier<List<FeatureSorter.StepFeatureData>> featuresPerStep;
    private final Function<Holder<Biome>, BiomeGenerationSettings> generationSettingsGetter;
    private final RandomState randomState;
    private final StructureManager structureManager;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    public PseudoChunkGen(ServerLevel level) {
        this.level = level;
        NoiseBasedChunkGenerator gen = (NoiseBasedChunkGenerator)level.getChunkSource().getGenerator();
        this.biomeSource = gen.getBiomeSource();
        this.settings = gen.generatorSettings();
        this.globalFluidPicker = Suppliers.memoize(() -> createFluidPicker(settings.value()));
        this.generationSettingsGetter = holder -> ((Biome)holder.value()).getGenerationSettings();
        this.featuresPerStep = Suppliers.memoize(
                () -> FeatureSorter.buildFeaturesPerStep(
                        List.copyOf(biomeSource.possibleBiomes()), holder -> ((BiomeGenerationSettings)generationSettingsGetter.apply(holder)).features(), true
                )
        );
        this.randomState = level.getChunkSource().randomState();
        this.structureManager = level.structureManager();
    }

    private static Aquifer.FluidPicker createFluidPicker(NoiseGeneratorSettings settings) {
        Aquifer.FluidStatus fluidStatus = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
        int i = settings.seaLevel();
        Aquifer.FluidStatus fluidStatus2 = new Aquifer.FluidStatus(i, settings.defaultFluid());
        Aquifer.FluidStatus fluidStatus3 = new Aquifer.FluidStatus(DimensionType.MIN_Y * 2, Blocks.AIR.defaultBlockState());
        return (j, k, l) -> k < Math.min(-54, i) ? fluidStatus : fluidStatus2;
    }



    // the blender is for smoothing terrain between different worldgens (like pre caves & cliffs vs post caves & cliffs)
    // for our purposes, we can ignore it
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState, StructureManager structureManager, ChunkAccess chunk) {
        // ChunkAccess implements HeightAccessor through BlockGetter. chunk.getHeightAccessorForGeneration() just returns chunk
        // ServerLevel also implements HeightAccessor
        NoiseSettings noiseSettings = this.settings.value().noiseSettings().clampToHeightAccessor(chunk.getHeightAccessorForGeneration());


        int minY = noiseSettings.minY();
        // If minY is 0, this is 0. If minY is negative, this is the negative height in cells.
        // this is an offset measured in cells
        int minCellY = Mth.floorDiv(minY, noiseSettings.getCellHeight());
        // dividing the height of the world by the cell height gives the number cells you can stack vertically
        int cellCountY = Mth.floorDiv(noiseSettings.height(), noiseSettings.getCellHeight());
        return cellCountY <= 0 ? CompletableFuture.completedFuture(chunk) : CompletableFuture.supplyAsync(Util.wrapThreadWithTaskName("wgen_fill_noise", (Supplier)(() -> {
            // highest chunk section
            // chunk is used to get the sectionIndex. Anything that implements LevelHeightAccessor can be substituted
            int topSectionIndex = chunk.getSectionIndex(cellCountY * noiseSettings.getCellHeight() - 1 + minY);
            int bottomSectionIndex = chunk.getSectionIndex(minY);
            Set<LevelChunkSection> set = Sets.<LevelChunkSection>newHashSet();

            for (int n = topSectionIndex; n >= bottomSectionIndex; n--) {
                LevelChunkSection levelChunkSection = chunk.getSection(n);
                levelChunkSection.acquire();
                set.add(levelChunkSection);
            }

            // this is generating the terrain and also setting the chunk sections accordingly
            // since we're not actually generating chunks, we can skip the sections related to mutating the sections
            ChunkAccess var20;
            try {
                var20 = this.doFill(blender, structureManager, randomState, chunk, minCellY, cellCountY);
            } finally {
                for (LevelChunkSection levelChunkSection3 : set) {
                    levelChunkSection3.release();
                }
            }

            return var20;
        })), Util.backgroundExecutor());
    }

    private ChunkAccess doFill(Blender blender, StructureManager structureManager, RandomState random, ChunkAccess chunk, int minCellY, int cellCountY) {
        // the chunk is eventually passed to the NoiseChunk constructor, which only takes the chunkPos
        NoiseChunk noiseChunk = chunk.getOrCreateNoiseChunk(chunkAccess -> this.createNoiseChunk(chunkAccess, structureManager, blender, random));
        // the heightmaps do actually store a ChunkAccess ref.
        // but these heightmaps are only used for storing height data
        // for our purposes, we can just use an array
        Heightmap heightmap = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap heightmap2 = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        ChunkPos chunkPos = chunk.getPos();
        int minBlockX = chunkPos.getMinBlockX();
        int minBlockZ = chunkPos.getMinBlockZ();
        Aquifer aquifer = noiseChunk.aquifer();
        noiseChunk.initializeForFirstCellX();
        BlockPos.MutableBlockPos mutableBlockPos = new BlockPos.MutableBlockPos();
        int cellWidth = ((NoiseChunkAccessor) noiseChunk).skyview$cellWidth();
        int cellHeight = ((NoiseChunkAccessor) noiseChunk).skyview$cellHeight();
        int cellCountX = 16 / cellWidth;
        int cellCountZ = 16 / cellWidth;

        for (int cellIndexX = 0; cellIndexX < cellCountX; cellIndexX++) {
            noiseChunk.advanceCellX(cellIndexX);

            for (int cellIndexZ = 0; cellIndexZ < cellCountZ; cellIndexZ++) {
                int topSectionIndex = chunk.getSectionsCount() - 1;
                LevelChunkSection topSection = chunk.getSection(topSectionIndex);

                for (int cellIndexY = cellCountY - 1; cellIndexY >= 0; cellIndexY--) {
                    noiseChunk.selectCellYZ(cellIndexY, cellIndexZ);

                    // this is iterating over blocks in the cell vertically.
                    // s is the offset from the cell's bottom, hence why s is [0, cellHeight - 1]
                    // cellHeight should be 8. QuartPos is used to index the noise, and they have a resolution 4 times less than a block.
                    // default noise settings also have the overworld cell height set to 2x the horizontal size
                    for (int cellY = cellHeight - 1; cellY >= 0; cellY--) {
                        int blockY = (minCellY + cellIndexY) * cellHeight + cellY;
                        // what. why are we ANDing this to 15
                        // bitmask probably. getting only the last 4 bits of the blockY
                        // isn't this just blockY % 16 ?
                        // a chunk section is 16 blocks high, so this is the section offset
                        int sectionY = blockY & 15;
                        int sectionIndex = chunk.getSectionIndex(blockY);
                        if (topSectionIndex != sectionIndex) {
                            topSectionIndex = sectionIndex;
                            topSection = chunk.getSection(sectionIndex);
                        }

                        // cellY as a percent of the cellHeight
                        double cellYPercent = (double)cellY / (double)cellHeight;
                        noiseChunk.updateForY(blockY, cellYPercent);

                        for (int cellX = 0; cellX < cellWidth; cellX++) {
                            int blockX = minBlockX + cellIndexX * cellWidth + cellX;
                            int sectionX = blockX & 15;
                            double cellXPercent = (double)cellX / (double)cellWidth;
                            noiseChunk.updateForX(blockX, cellXPercent);

                            for (int cellZ = 0; cellZ < cellWidth; cellZ++) {
                                int blockZ = minBlockZ + cellIndexZ * cellWidth + cellZ;
                                int sectionZ = blockZ & 15;
                                double cellZPercent = (double)cellZ / (double)cellWidth;
                                noiseChunk.updateForZ(blockZ, cellZPercent);

                                // I assume this should either be AIR or STONE
                                // I also assume that getInterpolatedState is using the cellPercent values we set while iterating
                                BlockState blockState = ((NoiseChunkAccessor)noiseChunk).skyview$getInterpolatedState();
                                if (blockState == null) {
                                    blockState = this.settings.value().defaultBlock();
                                }

                                // this just returns the block state we inputted. I assume this is for datapacks to modify
                                // maybe we can skip this? we're not interested in block state anyway
                                blockState = this.debugPreliminarySurfaceLevel(noiseChunk, blockX, blockY, blockZ, blockState);
                                if (blockState != AIR && !SharedConstants.debugVoidTerrain(chunk.getPos())) {
                                    topSection.setBlockState(sectionX, sectionY, sectionZ, blockState, false);
                                    // this is where the height is written. from this point, we can just grab blockY
                                    heightmap.update(sectionX, blockY, sectionZ, blockState);
                                    heightmap2.update(sectionX, blockY, sectionZ, blockState);
                                    if (aquifer.shouldScheduleFluidUpdate() && !blockState.getFluidState().isEmpty()) {
                                        mutableBlockPos.set(blockX, blockY, blockZ);
                                        // im going to assume we can skip this post processing
                                        chunk.markPosForPostprocessing(mutableBlockPos);
                                    }
                                }
                            }
                        }
                    }
                }
            }

            noiseChunk.swapSlices();
        }

        noiseChunk.stopInterpolation();
        return chunk;
    }

    private NoiseChunk createNoiseChunk(ChunkAccess chunk, StructureManager structureManager, Blender blender, RandomState random) {
        return NoiseChunk.forChunk(
                chunk,
                random,
                Beardifier.forStructuresInChunk(structureManager, chunk.getPos()),
                this.settings.value(),
                (Aquifer.FluidPicker)this.globalFluidPicker.get(),
                blender
        );
    }

    private BlockState debugPreliminarySurfaceLevel(NoiseChunk chunk, int x, int y, int z, BlockState state) {
        return state;
    }
}
