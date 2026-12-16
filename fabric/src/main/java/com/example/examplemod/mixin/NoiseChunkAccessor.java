package com.example.examplemod.mixin;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(NoiseChunk.class)
public interface NoiseChunkAccessor {
    @Accessor("cellWidth")
    int skyview$cellWidth();

    @Accessor("cellHeight")
    int skyview$cellHeight();

    @Accessor("cellNoiseMinY")
    int skyview$cellNoiseMinY();

    @Accessor("firstNoiseX")
    int skyview$firstNoiseX();

    @Accessor("firstNoiseZ")
    int skyview$firstNoiseZ();

    @Accessor("cellCountXZ")
    int skyview$cellCountXZ();

    @Accessor("cellCountY")
    int skyview$cellCountY();

    @Invoker("getInterpolatedState")
    BlockState skyview$getInterpolatedState();

    @Invoker("wrap")
    DensityFunction skyview$wrap(DensityFunction densityFunction);
}
