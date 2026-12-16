package com.example.examplemod;

import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

public class CloseButton extends AbstractButton {
    public MapScreen screen;
    public CloseButton(MapScreen screen) {
        super(0, 0, 40,20,Component.literal("Button"));
        this.screen = screen;
    }

    @Override
    public void onPress() {
        screen.onClose();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {

    }
}
