package com.example.examplemod.mixin;

import net.minecraft.world.level.block.state.BlockState;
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

    @Invoker("getInterpolatedState")
    BlockState skyview$getInterpolatedState();
}
