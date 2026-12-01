package com.example.examplemod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import java.awt.*;

public class MapScreen extends Screen {
    protected MapScreen() {
        super(Component.literal("Skyview Map"));
    }
    double drawCenterX = 0;
    double drawCenterY = 0;

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
//        guiGraphics.blit();
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(drawCenterX, drawCenterY, 0);

        Skyview.map.forEach((ChunkPos pos, ResourceLocation textureId) -> {
//            Skyview.LOGGER.info("%s".formatted(textureId.toString()));
            guiGraphics.blit(textureId, pos.getMinBlockX(), pos.getMinBlockZ(), 16, 16, 0, 0, 16, 16, 16,16);
        });
        int hello = guiGraphics.drawString(Minecraft.getInstance().font, "Hello", 0, 0, 0xff_ffff);
        guiGraphics.pose().popPose();
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        drawCenterX += dragX;
        drawCenterY += dragY;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }


}
