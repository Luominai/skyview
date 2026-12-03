package com.example.examplemod;

import com.example.examplemod.mixin.NoiseChunkAccessor;
import com.google.common.base.Suppliers;
import com.google.common.collect.Sets;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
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
    private final Holder<NoiseGeneratorSettings> settings;
    private final Supplier<Aquifer.FluidPicker> globalFluidPicker;
    private final BiomeSource biomeSource;
    private final Supplier<List<FeatureSorter.StepFeatureData>> featuresPerStep;
    private final Function<Holder<Biome>, BiomeGenerationSettings> generationSettingsGetter;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    public PseudoChunkGen(BiomeSource biomeSource, Holder<NoiseGeneratorSettings> settings) {
        this.settings = settings;
        this.globalFluidPicker = Suppliers.memoize(() -> createFluidPicker(settings.value()));
        this.biomeSource = biomeSource;
        this.generationSettingsGetter = holder -> ((Biome)holder.value()).getGenerationSettings();
        this.featuresPerStep = Suppliers.memoize(
                () -> FeatureSorter.buildFeaturesPerStep(
                        List.copyOf(biomeSource.possibleBiomes()), holder -> ((BiomeGenerationSettings)generationSettingsGetter.apply(holder)).features(), true
                )
        );
    }

    private static Aquifer.FluidPicker createFluidPicker(NoiseGeneratorSettings settings) {
        Aquifer.FluidStatus fluidStatus = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
        int i = settings.seaLevel();
        Aquifer.FluidStatus fluidStatus2 = new Aquifer.FluidStatus(i, settings.defaultFluid());
        Aquifer.FluidStatus fluidStatus3 = new Aquifer.FluidStatus(DimensionType.MIN_Y * 2, Blocks.AIR.defaultBlockState());
        return (j, k, l) -> k < Math.min(-54, i) ? fluidStatus : fluidStatus2;
    }

    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState, StructureManager structureManager, ChunkAccess chunk) {
        NoiseSettings noiseSettings = this.settings.value().noiseSettings().clampToHeightAccessor(chunk.getHeightAccessorForGeneration());
        int i = noiseSettings.minY();
        int j = Mth.floorDiv(i, noiseSettings.getCellHeight());
        int k = Mth.floorDiv(noiseSettings.height(), noiseSettings.getCellHeight());
        return k <= 0 ? CompletableFuture.completedFuture(chunk) : CompletableFuture.supplyAsync(Util.wrapThreadWithTaskName("wgen_fill_noise", (Supplier)(() -> {
            int l = chunk.getSectionIndex(k * noiseSettings.getCellHeight() - 1 + i);
            int m = chunk.getSectionIndex(i);
            Set<LevelChunkSection> set = Sets.<LevelChunkSection>newHashSet();

            for (int n = l; n >= m; n--) {
                LevelChunkSection levelChunkSection = chunk.getSection(n);
                levelChunkSection.acquire();
                set.add(levelChunkSection);
            }

            ChunkAccess var20;
            try {
                var20 = this.doFill(blender, structureManager, randomState, chunk, j, k);
            } finally {
                for (LevelChunkSection levelChunkSection3 : set) {
                    levelChunkSection3.release();
                }
            }

            return var20;
        })), Util.backgroundExecutor());
    }

    private ChunkAccess doFill(Blender blender, StructureManager structureManager, RandomState random, ChunkAccess chunk, int minCellY, int cellCountY) {
        NoiseChunk noiseChunk = chunk.getOrCreateNoiseChunk(chunkAccess -> this.createNoiseChunk(chunkAccess, structureManager, blender, random));
        Heightmap heightmap = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap heightmap2 = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        ChunkPos chunkPos = chunk.getPos();
        int i = chunkPos.getMinBlockX();
        int j = chunkPos.getMinBlockZ();
        Aquifer aquifer = noiseChunk.aquifer();
        noiseChunk.initializeForFirstCellX();
        BlockPos.MutableBlockPos mutableBlockPos = new BlockPos.MutableBlockPos();
        int k = ((NoiseChunkAccessor) noiseChunk).skyview$cellWidth();
        int l = ((NoiseChunkAccessor) noiseChunk).skyview$cellHeight();
        int m = 16 / k;
        int n = 16 / k;

        for (int o = 0; o < m; o++) {
            noiseChunk.advanceCellX(o);

            for (int p = 0; p < n; p++) {
                int q = chunk.getSectionsCount() - 1;
                LevelChunkSection levelChunkSection = chunk.getSection(q);

                for (int r = cellCountY - 1; r >= 0; r--) {
                    noiseChunk.selectCellYZ(r, p);

                    for (int s = l - 1; s >= 0; s--) {
                        int t = (minCellY + r) * l + s;
                        int u = t & 15;
                        int v = chunk.getSectionIndex(t);
                        if (q != v) {
                            q = v;
                            levelChunkSection = chunk.getSection(v);
                        }

                        double d = (double)s / (double)l;
                        noiseChunk.updateForY(t, d);

                        for (int w = 0; w < k; w++) {
                            int x = i + o * k + w;
                            int y = x & 15;
                            double e = (double)w / (double)k;
                            noiseChunk.updateForX(x, e);

                            for (int z = 0; z < k; z++) {
                                int aa = j + p * k + z;
                                int ab = aa & 15;
                                double f = (double)z / (double)k;
                                noiseChunk.updateForZ(aa, f);
                                BlockState blockState = ((NoiseChunkAccessor)noiseChunk).skyview$getInterpolatedState();
                                if (blockState == null) {
                                    blockState = this.settings.value().defaultBlock();
                                }

                                blockState = this.debugPreliminarySurfaceLevel(noiseChunk, x, t, aa, blockState);
                                if (blockState != AIR && !SharedConstants.debugVoidTerrain(chunk.getPos())) {
                                    levelChunkSection.setBlockState(y, u, ab, blockState, false);
                                    heightmap.update(y, t, ab, blockState);
                                    heightmap2.update(y, t, ab, blockState);
                                    if (aquifer.shouldScheduleFluidUpdate() && !blockState.getFluidState().isEmpty()) {
                                        mutableBlockPos.set(x, t, aa);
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
