package com.example.examplemod;

import net.minecraft.resources.ResourceLocation;

public class Landmark {
    public double worldX;
    public double worldZ;
    ResourceLocation texture;
    int width;
    int height;

    public Landmark(double worldX, double worldZ, ResourceLocation texture, int width, int height) {
        this.worldX = worldX;
        this.worldZ = worldZ;
        this.texture = texture;
        this.width = width;
        this.height = height;
    }
}
