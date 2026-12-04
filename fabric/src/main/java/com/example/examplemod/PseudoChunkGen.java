package com.example.examplemod;

import com.example.examplemod.mixin.NoiseChunkAccessor;
import com.google.common.base.Suppliers;
import com.google.common.collect.Sets;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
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

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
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
    public final Map<ChunkPos, int[]> chunks;
    public final List<Integer> currChunk;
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
        this.chunks = new HashMap<ChunkPos, int[]>();
        this.currChunk = new ArrayList<>();
    }

    public interface PerBlockFunction {
        public boolean call(int blockX, int blockY, int blockZ);
    }
    private void forEachBlock(NoiseChunk noiseChunk, int cellIndexX, int cellIndexY, int cellIndexZ, PerBlockFunction func) {
        int cellWidth = ((NoiseChunkAccessor)noiseChunk).skyview$cellWidth();
        int cellHeight = ((NoiseChunkAccessor)noiseChunk).skyview$cellHeight();
        int minBlockX = QuartPos.toBlock(((NoiseChunkAccessor)noiseChunk).skyview$firstNoiseX());
        int minBlockZ = QuartPos.toBlock(((NoiseChunkAccessor)noiseChunk).skyview$firstNoiseZ());
        int minCellY = ((NoiseChunkAccessor)noiseChunk).skyview$cellNoiseMinY();

        for (int cellX = 0; cellX < cellWidth; cellX++) {
            int blockX = minBlockX + cellIndexX * cellWidth + cellX;
            double cellXPercent = (double)cellX / (double)cellWidth;
            noiseChunk.updateForX(blockX, cellXPercent);

            for (int cellZ = 0; cellZ < cellWidth; cellZ++) {
                int blockZ = minBlockZ + cellIndexZ * cellWidth + cellZ;
                double cellZPercent = (double)cellZ / (double)cellWidth;
                noiseChunk.updateForZ(blockZ, cellZPercent);

                for (int cellY = cellHeight - 1; cellY >= 0; cellY--) {
                    int blockY = (minCellY + cellIndexY) * cellHeight + cellY;
                    double cellYPercent = (double)cellY / (double)cellHeight;
                    noiseChunk.updateForY(blockY, cellYPercent);

                    boolean stop = func.call(blockX, blockY, blockZ);
                    if (stop) {
                        break;
                    }
                }
            }
        }
    }

    public interface PerCellFunction {
        public void call(int cellIndexX, int cellIndexY, int cellIndexZ);
    }
    private void forEachCell(NoiseChunk noiseChunk, PerCellFunction func) {
        int cellCountX = ((NoiseChunkAccessor) noiseChunk).skyview$cellCountXZ();;
        int cellCountZ = ((NoiseChunkAccessor) noiseChunk).skyview$cellCountXZ();;
        int cellCountY = ((NoiseChunkAccessor) noiseChunk).skyview$cellCountY();

        for (int cellIndexX = 0; cellIndexX < cellCountX; cellIndexX++) {
            noiseChunk.advanceCellX(cellIndexX);
            for (int cellIndexZ = 0; cellIndexZ < cellCountZ; cellIndexZ++) {
                for (int cellIndexY = cellCountY - 1; cellIndexY >= 0; cellIndexY--) {
                    noiseChunk.selectCellYZ(cellIndexY, cellIndexZ);
                    func.call(cellIndexX, cellIndexY, cellIndexZ);
                }
            }
        }
    }

    public void scanChunk(int chunkX, int chunkZ) {
        NoiseSettings noiseSettings = this.settings.value().noiseSettings().clampToHeightAccessor(this.level);
        ChunkPos chunkPos = new ChunkPos(chunkX, chunkZ);
        int cellCountXZ = 16 / noiseSettings.getCellWidth();
//        Skyview.LOGGER.info("1");
        NoiseChunk noiseChunk = new NoiseChunk(
                cellCountXZ,
                this.randomState,
                chunkPos.getMinBlockX(),
                chunkPos.getMinBlockZ(),
                noiseSettings,
                Beardifier.forStructuresInChunk(structureManager, chunkPos),
                this.settings.value(),
                this.globalFluidPicker.get(),
                Blender.empty()
        );
//        Skyview.LOGGER.info("2");

        int cellCountX = ((NoiseChunkAccessor) noiseChunk).skyview$cellCountXZ();;
        int cellCountZ = ((NoiseChunkAccessor) noiseChunk).skyview$cellCountXZ();;
        int cellCountY = ((NoiseChunkAccessor) noiseChunk).skyview$cellCountY();
        int cellWidth = ((NoiseChunkAccessor)noiseChunk).skyview$cellWidth();
        int cellHeight = ((NoiseChunkAccessor)noiseChunk).skyview$cellHeight();
        int minBlockX = QuartPos.toBlock(((NoiseChunkAccessor)noiseChunk).skyview$firstNoiseX());
        int minBlockZ = QuartPos.toBlock(((NoiseChunkAccessor)noiseChunk).skyview$firstNoiseZ());
        int minCellY = ((NoiseChunkAccessor)noiseChunk).skyview$cellNoiseMinY();
        int[][] chunkData = new int[16][16];
        boolean[][] seen = new boolean[16][16]; // values defaults to false
        noiseChunk.initializeForFirstCellX();
//        Skyview.LOGGER.info("3");

        for (int cellIndexX = 0; cellIndexX < cellCountX; cellIndexX++) {
            noiseChunk.advanceCellX(cellIndexX);
//            Skyview.LOGGER.info("4");

            for (int cellIndexZ = 0; cellIndexZ < cellCountZ; cellIndexZ++) {
                // init a counter for this vertical stack of cells.
                // when this counter reaches 16, the surface is fully discovered
                int heightsDiscovered = 0;

                outsideCellLoop:
                for (int cellIndexY = cellCountY - 1; cellIndexY >= 0; cellIndexY--) {
                    noiseChunk.selectCellYZ(cellIndexY, cellIndexZ);
//                    Skyview.LOGGER.info("5");

                    for (int cellX = 0; cellX < cellWidth; cellX++) {
                        int blockX = minBlockX + cellIndexX * cellWidth + cellX;
                        double cellXPercent = (double)cellX / (double)cellWidth;
                        noiseChunk.updateForX(blockX, cellXPercent);
//                        Skyview.LOGGER.info("6");

                        for (int cellZ = 0; cellZ < cellWidth; cellZ++) {
                            int blockZ = minBlockZ + cellIndexZ * cellWidth + cellZ;
                            double cellZPercent = (double)cellZ / (double)cellWidth;
                            noiseChunk.updateForZ(blockZ, cellZPercent);
//                            Skyview.LOGGER.info("7");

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
//                                Skyview.LOGGER.info("8");

                                BlockState blockState = ((NoiseChunkAccessor)noiseChunk).skyview$getInterpolatedState();
//                                Skyview.LOGGER.info("9");
                                if (blockState == null) {
//                                    Skyview.LOGGER.info("[%s %s %s]".formatted(blockX, blockY, blockZ));
                                    heightsDiscovered += 1;
                                    seen[blockX - minBlockX][blockZ - minBlockZ] = true;
                                    chunkData[blockX - minBlockX][blockZ - minBlockZ] = blockY;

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
        }

        for (int[] row : chunkData) {
            String a = "";
            for (int val : row) {
                a += val;
                a += " ";
            }
            Skyview.LOGGER.info(a);
        }
    }

//    private void scanChunk(int chunkX, int chunkZ) {
//        NoiseSettings noiseSettings = this.settings.value().noiseSettings().clampToHeightAccessor(this.level);
//        ChunkPos chunkPos = new ChunkPos(chunkX, chunkZ);
//        int minBlockX = chunkPos.getMinBlockX();
//        int minBlockZ = chunkPos.getMinBlockZ();
//        int minBlockY = noiseSettings.minY();
//        int minCellY = Math.floorDiv(minBlockY, noiseSettings.getCellHeight());
//        int cellCountY = Math.floorDiv(noiseSettings.height(), noiseSettings.getCellHeight());
//        int cellCountXZ = 16 / noiseSettings.getCellWidth();
//        NoiseChunk noiseChunk = new NoiseChunk(
//                cellCountXZ,
//                this.randomState,
//                chunkPos.getMinBlockX(),
//                chunkPos.getMinBlockZ(),
//                noiseSettings,
//                Beardifier.forStructuresInChunk(structureManager, chunkPos),
//                this.settings.value(),
//                this.globalFluidPicker.get(),
//                Blender.empty()
//        );
//        int[] heightmap = new int[256];
//        int count = 0;
//        noiseChunk.initializeForFirstCellX();
//        int cellWidth = ((NoiseChunkAccessor) noiseChunk).skyview$cellWidth();
//        int cellHeight = ((NoiseChunkAccessor) noiseChunk).skyview$cellHeight();
//        int cellCountX = 16 / cellWidth;
//        int cellCountZ = 16 / cellWidth;
//
//        for (int cellIndexX = 0; cellIndexX < cellCountX; cellIndexX++) {
//            noiseChunk.advanceCellX(cellIndexX);
//
//            for (int cellIndexZ = 0; cellIndexZ < cellCountZ; cellIndexZ++) {
//
//                for (int cellIndexY = cellCountY - 1; cellIndexY >= 0; cellIndexY--) {
//                    noiseChunk.selectCellYZ(cellIndexY, cellIndexZ);
//                    for (int cellY = cellHeight - 1; cellY >= 0; cellY--) {
//                        int blockY = (minCellY + cellIndexY) * cellHeight + cellY;
//
//                        // cellY as a percent of the cellHeight
//                        double cellYPercent = (double)cellY / (double)cellHeight;
//                        noiseChunk.updateForY(blockY, cellYPercent);
//
//                        for (int cellX = 0; cellX < cellWidth; cellX++) {
//                            int blockX = minBlockX + cellIndexX * cellWidth + cellX;
//                            double cellXPercent = (double)cellX / (double)cellWidth;
//                            noiseChunk.updateForX(blockX, cellXPercent);
//
//                            for (int cellZ = 0; cellZ < cellWidth; cellZ++) {
//                                int blockZ = minBlockZ + cellIndexZ * cellWidth + cellZ;
//                                double cellZPercent = (double)cellZ / (double)cellWidth;
//                                noiseChunk.updateForZ(blockZ, cellZPercent);
//
//                                // I assume this should either be AIR or STONE
//                                // I also assume that getInterpolatedState is using the cellPercent values we set while iterating
//                                BlockState blockState = ((NoiseChunkAccessor)noiseChunk).skyview$getInterpolatedState();
//                                if (blockState == null) {
//                                    blockState = this.settings.value().defaultBlock();
//                                }
//                                if (blockState != AIR) {
//                                    heightmap[count] = blockY;
//                                    count++;
//                                }
//                            }
//                        }
//                    }
//                }
//            }
//        }
//    }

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
