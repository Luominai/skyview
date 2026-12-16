package com.example.examplemod;

import com.example.examplemod.storage.MapStorage;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * We establish a coordinate system using a translation on the map
 * The coordinate system has [0, 0] at the center of the screen. It emulates the Minecraft coordinate grid
 * We imagine a camera viewing this coordinate grid. It is defined by a position [x, z] and a resolution
 * We define a function that takes a world position and returns its position in the camera view
 * We also define that function's inverse
 */
public class MapScreen extends Screen {
    public static final int PLAYER_ROTATION_STEPS = 16;
    LocalPlayer player = Minecraft.getInstance().player;
    double blocksPerPixel = 1;
    double cameraWorldX = player.getX();
    double cameraWorldZ = player.getZ();
    Landmark hoveredLandmark = null;
    ResourceKey<Level> dim = player.clientLevel.dimension();
    MapStorage map = SkyviewClient.getMap(dim);
    final static List<Double> resolutions = new ArrayList<>(List.of(
            0.1074d, 0.1342d, 0.1678d, 0.2097d, 0.2621d, 0.32768d, 0.4096d, 0.512d, 0.64d, 0.8d, 1d, 1.25d, 2.25d, 3.35d, 5.0625d
    ));

    protected MapScreen() {
        super(Component.literal("Skyview Map"));
//        addRenderableWidget(new CloseButton(this));
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        drawMap(guiGraphics);
        drawPlayer(guiGraphics);
        drawLandmarks(guiGraphics);
        drawCoordinates(guiGraphics, mouseX, mouseY);
    }

    public void drawMap(GuiGraphics guiGraphics) {
        guiGraphics.pose().pushPose();
        // translate map so that [0,0] lies at the center. this aligns the map to the same coordinate system as the "camera"
        guiGraphics.pose().translate(width / 2.0, height / 2.0, 0);
        // we simulate camera movement by inverting the movement and applying it to the map. this is a world grid translation
        guiGraphics.pose().translate(-cameraWorldX / blocksPerPixel, -cameraWorldZ / blocksPerPixel, 0);
        // we scale the map inversely according to our resolution. scale affects the world grid so this must be applied before any world grid translations
        guiGraphics.pose().scale((float) (1 / blocksPerPixel), (float) (1 / blocksPerPixel), 0);
        // draw texture
        map.regions.forEach(((pos, region) -> {
            region.chunks.forEach((cPos, chunk) -> {
                if (chunk.texture == null) {
                    chunk.texture = SkyviewClient.bake(chunk.surface);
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
        float playerRotation = ((float) player.getYRot() / 360f * PLAYER_ROTATION_STEPS) / PLAYER_ROTATION_STEPS * 360f;
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(width / 2.0, height / 2.0, 0);
        // unlike with the map, we don't want the player icon texture to scale in size. so we apply the scaling to the translation only
        guiGraphics.pose().translate(-cameraWorldX / blocksPerPixel, -cameraWorldZ / blocksPerPixel, 0);
        guiGraphics.pose().translate(player.getX() / blocksPerPixel, player.getZ() / blocksPerPixel, 0);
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

    public void drawLandmarks(GuiGraphics guiGraphics) {
        map.landmarks.forEach((landmark -> {
            drawLandmark(guiGraphics, landmark);
        }));
    }

    public void drawLandmark(GuiGraphics guiGraphics, Landmark landmark) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(width / 2.0, height / 2.0, 0);
        guiGraphics.pose().translate(-cameraWorldX / blocksPerPixel, -cameraWorldZ / blocksPerPixel, 0);
        guiGraphics.pose().translate(landmark.worldX / blocksPerPixel, landmark.worldZ / blocksPerPixel, 0);
        guiGraphics.pose().scale(0.75f, 0.75f, 0);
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

    // get the world distance between pos and our camera. convert to pixel distance, then align to coordinate grid
    public double worldXToScreenX(double worldX) { return ((worldX - cameraWorldX) / blocksPerPixel) + width / 2.0; }
    public double worldZToScreenZ(double worldZ) { return ((worldZ - cameraWorldZ) / blocksPerPixel) + height / 2.0; }
    public double screenXToWorldX(double screenX) { return ((screenX - width / 2.0) * blocksPerPixel) + cameraWorldX; }
    public double screenZToWorldZ(double screenZ) { return ((screenZ - height / 2.0) * blocksPerPixel) + cameraWorldZ; }
    public void increaseBlocksPerPixel() { blocksPerPixel = resolutions.get(Math.min(resolutions.indexOf(blocksPerPixel) + 1, resolutions.size() - 1)) ; }
    public void decreaseBlocksPerPixel() { blocksPerPixel = resolutions.get(Math.min(resolutions.indexOf(blocksPerPixel) - 1, resolutions.size() - 1)) ; }

    public void updateHover(double mouseX, double mouseY) {
        Landmark closest = null;
        double closestScreenDistance = Double.MAX_VALUE;
        for (Landmark landmark : map.landmarks) {
            double screenDistance = Math.hypot(worldXToScreenX(landmark.worldX) - mouseX, worldZToScreenZ(landmark.worldZ) - mouseY);
            if (screenDistance < closestScreenDistance) {
                closestScreenDistance = screenDistance;
                closest = landmark;
            }
//            Skyview.LOGGER.info("%s".formatted(screenDistance));
        }
        if (closestScreenDistance < 6) {
            hoveredLandmark = closest;
        }
        else {
            hoveredLandmark = null;
        }
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        updateHover(mouseX, mouseY);
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        cameraWorldX -= dragX * blocksPerPixel;
        cameraWorldZ -= dragY * blocksPerPixel;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // get the world pos of the mouse before scale change. we want the mouse to point to this same position after scale change
        double worldX = screenXToWorldX(mouseX);
        double worldZ = screenZToWorldZ(mouseY);
        if (scrollY < 0) { increaseBlocksPerPixel(); }
        if (scrollY > 0) { decreaseBlocksPerPixel(); }
        // from the stored world position, figure out the corresponding screen position under the new scale
        double screenX = worldXToScreenX(worldX);
        double screenZ = worldZToScreenZ(worldZ);
        // move the camera so that the stored world position stays at the same screen position post scale change
        cameraWorldX += (screenX - mouseX) * blocksPerPixel;
        cameraWorldZ += (screenZ - mouseY) * blocksPerPixel;
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_2) {
            if (hoveredLandmark != null) {
                addRenderableWidget(new LandmarkOptionsWidget(this, (int) mouseX, (int) mouseY));
            }
            else {
                map.landmarks.add(new Landmark(
                        screenXToWorldX(mouseX),
                        screenZToWorldZ(mouseY),
                        ResourceLocation.parse("textures/item/cookie.png"),
                        16, 16
                ));
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
