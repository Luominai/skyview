package com.example.examplemod;

import com.example.examplemod.storage.MapStorage;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

/**
 * The coordinate system is not intuitive to me. It works fine if we're just placing stuff on screen coords
 * But many things are placed at world coords
 * I want a model that lets me place textures at world positions,
 * and have those world positions automatically update as you move the map and zoom in / out
 */
public class MapScreen extends Screen {
    public static final int PLAYER_ROTATION_STEPS = 16;
    double playerX = Minecraft.getInstance().player.getBlockX();
    double playerZ = Minecraft.getInstance().player.getBlockZ();
    double drawOffsetX = 0;
    double drawOffsetZ = 0;
    int scaleIndex = 6;
    float[] scales = {
            0.1074f, 0.1342f, 0.1678f, 0.2097f, 0.2621f, 0.32768f, 0.4096f, 0.512f, 0.64f, 0.8f, 1f, 1.25f, 2.25f, 3.35f, 5.0625f
    };
    boolean editingLandmark = false;
//    double snapshotMouseX = 0;
//    double snapshotMouseZ = 0;
//    double snapshotDrawOffsetX = 0;
//    double snapshotDrawOffsetZ = 0;

    ResourceKey<Level> dim = Minecraft.getInstance().player.clientLevel.dimension();
    MapStorage map = SkyviewClient.getMap(dim);

    protected MapScreen() {
        super(Component.literal("Skyview Map"));
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        // Map Context
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(width / 2, height / 2, 0); // center the map
        guiGraphics.pose().translate(-drawOffsetX, -drawOffsetZ, 0); // movement due to mouse drag
        drawMap(guiGraphics);
        map.landmarks.forEach(landmark -> drawLandmark(guiGraphics, landmark));
        drawPlayer(guiGraphics);
        guiGraphics.pose().popPose();

        // Screen Context
        // Screen Context
        drawCoordinates(guiGraphics, mouseX, mouseY);
    }

    public void drawLandmark(GuiGraphics guiGraphics, Landmark landmark) {
        double screenX = worldXToScreenX(landmark.worldX);
        double screenZ = worldZToScreenZ(landmark.worldZ);
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(screenX, screenZ, 0);
        guiGraphics.pose().translate(-landmark.width / 2.0, -landmark.height / 2.0, 0);
        guiGraphics.blit(
                landmark.texture,
                0, 0,
                landmark.width, landmark.height,
                0, 0,
                landmark.width, landmark.height,
                landmark.width, landmark.height
        );
        guiGraphics.pose().popPose();
    }

    public void drawCoordinates(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int worldX = (int) screenXToWorldX(mouseX);
        int worldZ = (int) screenZToWorldZ(mouseY);
        int height = 0;
        if (map.containsPos(worldX, worldZ)) {
            height = map.height(worldX, worldZ);
        }
        guiGraphics.pose().pushPose();
        guiGraphics.drawCenteredString(Minecraft.getInstance().font, "%s %s %s".formatted(worldX, height, worldZ), width / 2, 0, 0xFFFFFFFF);
        guiGraphics.drawCenteredString(Minecraft.getInstance().font, "%s %s".formatted(worldX >> 4, worldZ >> 4), width / 2, 16, 0xFFFFFFFF);
        guiGraphics.pose().popPose();
    }

    public void drawMap(GuiGraphics guiGraphics) {
        float scale = scales[scaleIndex];
        guiGraphics.pose().pushPose();
        // scale the map (subsequent transformations are affected by scaling
        guiGraphics.pose().scale(scale, scale, 0);
        // center the map on the player pos. The player's pos is affected by scaling
        guiGraphics.pose().translate(-playerX, -playerZ, 0);
        // draw texture
        map.regions.forEach(((pos, region) -> {
            region.chunks.forEach((cPos, chunk) -> {
                if (chunk.texture == null) {
                    ResourceLocation textureId = SkyviewClient.bake(
                            chunk.surface.height(),
                            chunk.surface.isWater(),
                            chunk.surface.minY(),
                            chunk.surface.maxY(),
                            SkyviewClient.NUM_COLORS
                    );
                    chunk.texture = textureId;
                }

                guiGraphics.blit(
                        chunk.texture,
                        cPos.getMinBlockX(), cPos.getMinBlockZ(),
                        16, 16,
                        0, 0,
                        16, 16,
                        16, 16
                );
            });
        }));

        guiGraphics.pose().popPose();
    }

    public void drawPlayer(GuiGraphics guiGraphics) {
        float playerRotation = ((float) Math.round(Minecraft.getInstance().player.getYRot() / 360f * PLAYER_ROTATION_STEPS) / PLAYER_ROTATION_STEPS) * 360f;
        guiGraphics.pose().pushPose();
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

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
//        return super.mouseClicked(mouseX, mouseY, button);
        if (button == GLFW.GLFW_MOUSE_BUTTON_2) {
            editingLandmark = true;
            map.landmarks.add(new Landmark(
                    screenXToWorldX(mouseX - width/2),
                    screenZToWorldZ(mouseY - height/2),
                    ResourceLocation.parse("textures/item/cookie.png"),
                    16, 16
            ));
        }
        return true;
    }
}
