package org.shipwrights.vskinematics.fabric;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.shipwrights.vskinematics.VSKinematicsConfig;

@Environment(EnvType.CLIENT)
public class VSKinematicsConfigScreen extends Screen {

    private static final int BUTTON_WIDTH  = 200;
    private static final int BUTTON_HEIGHT = 20;
    private static final int SPACING       = 28;
    private static final double MAX_ANVIL_SCALAR = 2.0;

    private final Screen parent;

    private boolean tntPhysicsEnabled;
    private boolean fallingBlockPhysicsEnabled;
    private boolean fallingBlockDamageEnabled;
    private double  anvilDamageScalar;

    public VSKinematicsConfigScreen(final Screen parent) {
        super(Component.literal("VS Kinematics"));
        this.parent                     = parent;
        this.tntPhysicsEnabled          = VSKinematicsConfig.tntPhysicsEnabled;
        this.fallingBlockPhysicsEnabled = VSKinematicsConfig.fallingBlockPhysicsEnabled;
        this.fallingBlockDamageEnabled  = VSKinematicsConfig.fallingBlockDamageEnabled;
        this.anvilDamageScalar          = VSKinematicsConfig.anvilDamageScalar;
    }

    @Override
    protected void init() {
        final int cx    = this.width / 2;
        final int left  = cx - BUTTON_WIDTH / 2;
        int y           = this.height / 4;

        addRenderableWidget(
            CycleButton.onOffBuilder(tntPhysicsEnabled)
                .create(left, y, BUTTON_WIDTH, BUTTON_HEIGHT,
                    Component.literal("TNT Physics"),
                    (btn, val) -> tntPhysicsEnabled = val));
        y += SPACING;

        addRenderableWidget(
            CycleButton.onOffBuilder(fallingBlockPhysicsEnabled)
                .create(left, y, BUTTON_WIDTH, BUTTON_HEIGHT,
                    Component.literal("Falling Block Physics"),
                    (btn, val) -> fallingBlockPhysicsEnabled = val));
        y += SPACING;

        addRenderableWidget(
            CycleButton.onOffBuilder(fallingBlockDamageEnabled)
                .create(left, y, BUTTON_WIDTH, BUTTON_HEIGHT,
                    Component.literal("Falling Block Damage"),
                    (btn, val) -> fallingBlockDamageEnabled = val));
        y += SPACING;

        addRenderableWidget(new AnvilDamageSlider(left, y, BUTTON_WIDTH, BUTTON_HEIGHT));

        addRenderableWidget(
            Button.builder(Component.literal("Done"), btn -> onClose())
                .bounds(cx - 100, this.height - 40, 200, BUTTON_HEIGHT)
                .build());
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, this.title, this.width / 2, 15, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        VSKinematicsConfig.tntPhysicsEnabled          = tntPhysicsEnabled;
        VSKinematicsConfig.fallingBlockPhysicsEnabled = fallingBlockPhysicsEnabled;
        VSKinematicsConfig.fallingBlockDamageEnabled  = fallingBlockDamageEnabled;
        VSKinematicsConfig.anvilDamageScalar        = (float) anvilDamageScalar;
        VSKinematicsConfig.save();
        minecraft.setScreen(parent);
    }

    private class AnvilDamageSlider extends AbstractSliderButton {
        AnvilDamageSlider(final int x, final int y, final int width, final int height) {
            super(x, y, width, height, Component.empty(),
                VSKinematicsConfigScreen.this.anvilDamageScalar / MAX_ANVIL_SCALAR);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(
                String.format("Anvil Damage Scalar: %.2f", value * MAX_ANVIL_SCALAR)));
        }

        @Override
        protected void applyValue() {
            VSKinematicsConfigScreen.this.anvilDamageScalar = value * MAX_ANVIL_SCALAR;
        }
    }
}
