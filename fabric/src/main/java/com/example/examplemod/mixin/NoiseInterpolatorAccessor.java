package com.example.examplemod.mixin;

import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NoiseChunk.NoiseInterpolator.class)
public interface NoiseInterpolatorAccessor {
    @Accessor("noise000")
    double skyview$noise000();
    @Accessor("noise001")
    double skyview$noise001();
    @Accessor("noise100")
    double skyview$noise100();
    @Accessor("noise101")
    double skyview$noise101();
    @Accessor("noise010")
    double skyview$noise010();
    @Accessor("noise011")
    double skyview$noise011();
    @Accessor("noise110")
    double skyview$noise110();
    @Accessor("noise111")
    double skyview$noise111();
}
