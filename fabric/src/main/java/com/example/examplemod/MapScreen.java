package com.example.examplemod;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

public class MapScreen extends Screen {
    public static final int PLAYER_ROTATION_STEPS = 16;

    protected MapScreen() {
        super(Component.literal("Skyview Map"));
    }
    double drawCenterX = 0;
    double drawCenterZ = 0;
    int scaleIndex = 6;
    float[] scales = {
            0.1074f, 0.1342f, 0.1678f, 0.2097f, 0.2621f, 0.32768f, 0.4096f, 0.512f, 0.64f, 0.8f, 1f, 1.25f, 2.25f, 3.35f, 5.0625f
    };

    @Override
    protected void init() {
        super.init();
        drawCenterX = minecraft.player.getBlockX();
        drawCenterZ = minecraft.player.getBlockZ();
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        float scale = scales[scaleIndex];
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(-drawCenterX, -drawCenterZ, 0);
        guiGraphics.pose().translate(width / 2 * scale, height / 2, 0);
        guiGraphics.pose().scale(scale, scale, 0);
        Skyview.map.forEach((ChunkPos pos, ResourceLocation textureId) -> {
            guiGraphics.blit(textureId, pos.getMinBlockX(), pos.getMinBlockZ(), 16, 16, 0, 0, 16, 16, 16,16);
        });
        guiGraphics.pose().popPose();

        guiGraphics.pose().pushPose();
        float playerRotation = ((float) Math.round(minecraft.player.getYRot() / 360f * PLAYER_ROTATION_STEPS) / PLAYER_ROTATION_STEPS) * 360f;
        guiGraphics.pose().translate(-drawCenterX, -drawCenterZ, 0);
        guiGraphics.pose().translate(width / 2 * scale, height / 2, 0);
        float playerX = minecraft.player.getBlockX() * scale;
        float playerZ = minecraft.player.getBlockZ() * scale;
        guiGraphics.pose().translate(playerX, playerZ, 0);
        // rotation messes up the axis, so we translate into position first
        guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(180 + playerRotation));
        // center the player icon. i assume blit / drawTexture has its origin at the top left
        guiGraphics.pose().translate(-2.5, -3.5, 0);

        // copied these numbers from Hoofprint
        guiGraphics.blit(ResourceLocation.parse(
                        "textures/map/decorations/player.png"),
                0, 0,
                5, 7, 2,
                0, 5, 7,
                8, 8
        );
        guiGraphics.pose().popPose();

        guiGraphics.pose().pushPose();
        int hello = guiGraphics.drawString(Minecraft.getInstance().font, "Hello", width / 2, 0, 0xff_ffff);
        guiGraphics.pose().popPose();
    }

    double worldXToRenderX(double worldX) {
        return (width / 2.0) + worldX - drawCenterX;
    }

    double worldZToRenderZ(double worldZ) {
        return (width / 2.0) + worldZ - drawCenterZ;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        drawCenterX -= dragX;
        drawCenterZ -= dragY;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY > 0) {
            scaleIndex = Math.min(scaleIndex + 1, scales.length - 1);
        }
        else if (scrollY < 0) {
            scaleIndex = Math.max(scaleIndex - 1, 0);
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
