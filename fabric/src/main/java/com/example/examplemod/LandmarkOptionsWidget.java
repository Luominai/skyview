package com.example.examplemod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class LandmarkOptionsWidget extends AbstractContainerWidget {
    public List<AbstractWidget> widgets = new ArrayList<>();
    public MapScreen screen;
    public int x;
    public int y;

    public LandmarkOptionsWidget(MapScreen screen, int x, int y) {
        super(x, y, 40, 80, Component.literal("Container"));
        this.screen = screen;
        widgets.add(new CloseButton(screen));
        widgets.add(new CloseButton(screen));
        this.x = x;
        this.y = y;
    }

    @Override
    protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        for (int i = 0; i < widgets.size(); i++) {
            AbstractWidget widget = widgets.get(i);
            widget.setX(x);
            widget.setY(y + 20 * i);
            widget.render(guiGraphics, mouseX, mouseY, partialTick);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {

    }

    @Override
    public List<? extends GuiEventListener> children() {
        return this.widgets;
    }
}
