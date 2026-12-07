package com.example.examplemod;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import java.awt.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.example.examplemod.Skyview.bake;
import static com.example.examplemod.Skyview.mapData;

public class MapScreen extends Screen {
    public static final int PLAYER_ROTATION_STEPS = 16;

    protected MapScreen() {
        super(Component.literal("Skyview Map"));
    }
    double playerX = 0;
    double playerZ = 0;
    double drawOffsetX = 0;
    double drawOffsetZ = 0;
    int scaleIndex = 6;
    float[] scales = {
            0.1074f, 0.1342f, 0.1678f, 0.2097f, 0.2621f, 0.32768f, 0.4096f, 0.512f, 0.64f, 0.8f, 1f, 1.25f, 2.25f, 3.35f, 5.0625f
    };
    static boolean loadedDisk;

    @Override
    protected void init() {
        super.init();
        drawOffsetX = 0;
        drawOffsetZ = 0;
        playerX = minecraft.player.getBlockX();
        playerZ = minecraft.player.getBlockZ();

        if (!loadedDisk) {
            loadDisk();
            loadedDisk = true;
        }
    }

    public static void loadDisk() {
        try {
            Files.createDirectories(ChunkScan.getFolder());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        try {
            for (Path path : Files.list(ChunkScan.getFolder()).toList()) {
                ClientLevel world = Minecraft.getInstance().level;
                ChunkScan data = ChunkScan.load(path);
                mapData.put(new ChunkPos(data.chunkX(), data.chunkZ()), data);
                bake(data.chunkX(), data.chunkZ(), data.height(), data.isWater(), world.getMinBuildHeight(), world.getMaxBuildHeight(), 32);
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        float scale = scales[scaleIndex];
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        drawMap(guiGraphics);
        drawPlayer(guiGraphics);
        drawCoordinates(guiGraphics, mouseX, mouseY);
    }

    public double screenXToWorldX(double screenX) {
        // the map is centered on the player, who should be at (width/2, height/2) by default
        double screenXFromPlayer = screenX - ((double) width / 2.0);
        // if there is draw offset, we add it to the screenDistance
        screenXFromPlayer += drawOffsetX;
        // the world distance per screen distance from the player is inversely proportional to scale
        // lower scale means each screenX is more worldX
        double worldXFromPlayer = screenXFromPlayer / scales[scaleIndex];
        // the above world distance is relative to the player. add player pos to normalize to world origin
        double absoluteWorldX = worldXFromPlayer + playerX;
        return absoluteWorldX;
    }

    public double screenZToWorldZ(double screenZ) {
        // the map is centered on the player, who should be at (width/2, height/2) by default
        double screenZFromPlayer = screenZ - ((double) height / 2.0);
        // if there is draw offset, we add it to the screenDistance
        screenZFromPlayer += drawOffsetZ;
        // the world distance per screen distance from the player is inversely proportional to scale
        // lower scale means each screenZ is more worldZ
        double worldZFromPlayer = screenZFromPlayer / scales[scaleIndex];
        // the above world distance is relative to the player. add player pos to normalize to world origin
        double absoluteWorldZ = worldZFromPlayer + playerZ;
        return absoluteWorldZ;
    }

    // reverse the math in screenXToWorldX
    public double worldXToScreenX(double worldX) {
        double worldXFromPlayer = worldX - playerX;
        double screenXFromPlayer = worldXFromPlayer * scales[scaleIndex];
        double absoluteScreenX = screenXFromPlayer - drawOffsetX + ((double) width / 2.0);
        return absoluteScreenX;
    }

    public double worldZToScreenZ(double worldZ) {
        double worldZFromPlayer = worldZ - playerZ;
        double screenZFromPlayer = worldZFromPlayer * scales[scaleIndex];
        double absoluteScreenZ = screenZFromPlayer - drawOffsetZ + ((double) height / 2.0);
        return absoluteScreenZ;
    }

    public void drawCoordinates(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int worldX = (int) screenXToWorldX(mouseX);
        int worldZ = (int) screenZToWorldZ(mouseY);
        ChunkPos pos = new ChunkPos(worldX / 16, worldZ / 16);
        int height = 0;
        if (mapData.containsKey(pos)) {
            height = mapData.get(pos).height()[worldX % 16][worldZ % 16];
        }
        guiGraphics.pose().pushPose();
        guiGraphics.drawCenteredString(Minecraft.getInstance().font, "%s %s %s".formatted(worldX, height, worldZ), width / 2, 0, 0xFFFFFFFF);
        guiGraphics.pose().popPose();
    }

    public void drawMap(GuiGraphics guiGraphics) {
        float scale = scales[scaleIndex];
        guiGraphics.pose().pushPose();
        // draw offset due to mouse movement
        guiGraphics.pose().translate(-drawOffsetX, -drawOffsetZ, 0);
        // translate everything towards the center of the screen
        guiGraphics.pose().translate(width / 2, height / 2, 0);
        // scale the map (subsequent transformations are affected by scaling
        guiGraphics.pose().scale(scale, scale, 0);
        // center the map on the player pos. The player's pos is affected by scaling
        guiGraphics.pose().translate(-playerX, -playerZ, 0);
        // draw textures
        Skyview.map.forEach((ChunkPos pos, ResourceLocation textureId) -> {
            guiGraphics.blit(
                    textureId,
                    pos.getMinBlockX(), pos.getMinBlockZ(),
                    16, 16,
                    0, 0,
                    16, 16,
                    16,16
            );
        });
        guiGraphics.pose().popPose();
    }

    public void drawPlayer(GuiGraphics guiGraphics) {
        float playerRotation = ((float) Math.round(minecraft.player.getYRot() / 360f * PLAYER_ROTATION_STEPS) / PLAYER_ROTATION_STEPS) * 360f;
        guiGraphics.pose().pushPose();
        // draw offset due to mouse movement. The map will be centered on the player so there's no need to factor in playerX/Z
        guiGraphics.pose().translate(-drawOffsetX, -drawOffsetZ, 0);
        // translate everything towards the center of the screen
        guiGraphics.pose().translate(width / 2, height / 2, 0);
        // rotate player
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
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        drawOffsetX -= dragX;
        drawOffsetZ -= dragY;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // get the world pos of the mouse before scale change. we want the mouse to point to this same position after scale change
        double worldX = screenXToWorldX(mouseX);
        double worldZ = screenZToWorldZ(mouseY);
//        Skyview.LOGGER.info("orig screen pos: %s %s".formatted(mouseX, mouseY));
//        Skyview.LOGGER.info("world pos: %s %s".formatted(worldX, worldZ));
        // zoom in
        if (scrollY > 0) {
            scaleIndex = Math.min(scaleIndex + 1, scales.length - 1);
        }
        // zoom out
        else if (scrollY < 0) {
            scaleIndex = Math.max(scaleIndex - 1, 0);
        }
        // from the stored world position, figure out the corresponding screen position under the new scale
        double screenX = worldXToScreenX(worldX);
        double screenZ = worldZToScreenZ(worldZ);
//        Skyview.LOGGER.info("new screen pos: %s %s".formatted(screenX, screenZ));
//        Skyview.LOGGER.info("reconstructed world pos: %s %s".formatted(screenXToWorldX(screenX), screenZToWorldZ(screenZ)));
        drawOffsetX += (screenX - mouseX);
        drawOffsetZ += (screenZ - mouseY);
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
