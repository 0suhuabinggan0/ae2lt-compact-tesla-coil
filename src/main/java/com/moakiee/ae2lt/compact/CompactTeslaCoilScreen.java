package com.moakiee.ae2lt.compact;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.moakiee.ae2lt.client.machine.TeslaCoilModeButton;
import com.moakiee.ae2lt.client.frequency.FrequencyBindingClient;
import com.moakiee.ae2lt.client.widgets.TextureToggleButton;
import com.moakiee.ae2lt.machine.teslacoil.TeslaCoilMode;
import com.moakiee.ae2lt.menu.LargeStackAppEngSlot;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Compact Tesla coil screen. The panel uses the same 176x178 AE2LT background
 * and the same toolbar/tooltip look, with one bounded input slot (dust or
 * overload crystal with the appropriate upgrade), one matrix slot and two
 * independent upgrade-card slots.
 */
public final class CompactTeslaCoilScreen extends AbstractContainerScreen<CompactTeslaCoilMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.fromNamespaceAndPath("ae2lt_compact", "textures/gui/tesla_coil.png");

    private TeslaCoilModeButton modeButton;
    private TextureToggleButton frequencyButton;

    public CompactTeslaCoilScreen(CompactTeslaCoilMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 178;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 73;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
    }

    @Override
    protected void init() {
        super.init();
        positionMachineSlots();

        this.frequencyButton = FrequencyBindingClient.createToolbarButton(this.menu);
        this.frequencyButton.setPosition(this.leftPos - 19, this.topPos + 22);
        this.frequencyButton.setTooltipAt(0, List.of(Component.translatable("ae2lt.gui.frequency.bind")));
        this.frequencyButton.setTooltip(Tooltip.create(Component.translatable("ae2lt.gui.frequency.bind")));
        this.addRenderableWidget(this.frequencyButton);

        this.modeButton = new TeslaCoilModeButton(button -> this.menu.clientCycleMode());
        this.modeButton.setPosition(this.leftPos - 19, this.topPos + 40);
        this.addRenderableWidget(this.modeButton);
        this.updateModeButton();
    }

    private void positionMachineSlots() {
        int[][] positions = {
                {26, 31},   // matrix, original position
                {80, 31},   // dust, original position
                {158, 4},   // direct-EHV upgrade card
                {140, 4}    // overload-crystal upgrade card
        };
        try {
            Field fieldX = Slot.class.getDeclaredField("x");
            Field fieldY = Slot.class.getDeclaredField("y");
            fieldX.setAccessible(true);
            fieldY.setAccessible(true);
            for (int i = 0; i < positions.length && i < this.menu.slots.size(); i++) {
                Slot slot = this.menu.getSlot(i);
                fieldX.setInt(slot, positions[i][0]);
                fieldY.setInt(slot, positions[i][1]);
            }
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unable to position compact Tesla coil slots", exception);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        this.updateModeButton();
    }

    private void updateModeButton() {
        if (this.modeButton != null) {
            boolean highVoltage = this.menu.getMode() == CompactTeslaCoilBlockEntity.Mode.HIGH_VOLTAGE;
            this.modeButton.setMode(highVoltage
                    ? TeslaCoilMode.HIGH_VOLTAGE
                    : TeslaCoilMode.EXTREME_HIGH_VOLTAGE);
            Component current = Component.translatable(highVoltage
                    ? "ae2lt.gui.tesla_coil.mode.high_voltage"
                    : "ae2lt.gui.tesla_coil.mode.extreme_high_voltage");
            Component next = Component.translatable(highVoltage
                    ? "ae2lt.gui.tesla_coil.mode.extreme_high_voltage"
                    : "ae2lt.gui.tesla_coil.mode.high_voltage");
            this.modeButton.setTooltip(Tooltip.create(
                    Component.translatable("ae2lt.gui.tesla_coil.mode.button", current)
                            .append("\n")
                            .append(Component.translatable("ae2lt.gui.tesla_coil.mode.click_to_switch", next))));
            this.modeButton.active = !this.menu.locked;
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);

        // The original panel already contains the matrix and dust slot frames.
        // Draw the two independent upgrade slot frames.
        this.drawSlotFrame(graphics, this.leftPos + 158, this.topPos + 4);
        this.drawSlotFrame(graphics, this.leftPos + 140, this.topPos + 4);
        this.drawEnergyBar(graphics);
        this.drawProgressBar(graphics);
    }

    private void drawSlotFrame(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF9A9A9A);
        graphics.fill(x, y, x + 16, y + 16, 0xFFB8B8B8);
        graphics.fill(x, y, x + 16, y + 1, 0xFF6E6E6E);
        graphics.fill(x, y, x + 1, y + 16, 0xFF6E6E6E);
    }

    private void drawEnergyBar(GuiGraphics graphics) {
        int x = this.leftPos + 116;
        int y = this.topPos + 30;
        double ratio = this.menu.getEnergyCapacity() <= 0L
                ? 0.0
                : Math.min(1.0, (double) this.menu.storedEnergy / (double) this.menu.getEnergyCapacity());
        graphics.fill(x, y, x + 6, y + 18, 0xFF202020);
        graphics.fill(x + 1, y + 1, x + 5, y + 17, 0xFF4C4C4C);
        int fill = (int) Math.round(16.0 * ratio);
        if (fill > 0) {
            graphics.fill(x + 1, y + 17 - fill, x + 5, y + 17, 0xFF2BCBFF);
        }
    }

    private void drawProgressBar(GuiGraphics graphics) {
        // Keep energy and work progress as two separate indicators.
        int x = this.leftPos + 116;
        int y = this.topPos + 52;
        int width = 42;
        int fill = (int) Math.round((double) (width - 2) * this.menu.getProgress());
        graphics.fill(x, y, x + width, y + 6, 0xFF202020);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 5, 0xFF4C4C4C);
        if (fill > 0) {
            graphics.fill(x + 1, y + 1, x + 1 + fill, y + 5, 0xFF62E36B);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        // Counts are drawn after the container screen so item sprites and labels
        // never cover them.
        for (int i = 0; i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.getSlot(i);
            if (!(slot instanceof LargeStackAppEngSlot bigSlot) || !slot.hasItem()) {
                continue;
            }
            long amount = bigSlot.getDisplayedAmount();
            if (amount > 1L) {
                drawCount(graphics, formatCount(amount),
                        this.leftPos + slot.x, this.topPos + slot.y);
            }
        }

        if (this.menu.getCarried().isEmpty()) {
            this.renderCustomTooltips(graphics, mouseX, mouseY);
        }
    }

    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
        if (!(slot instanceof LargeStackAppEngSlot bigSlot)) {
            super.renderSlot(graphics, slot);
            return;
        }
        ItemStack displayed = bigSlot.getItem();
        if (displayed.isEmpty()) {
            return;
        }
        if (slot == this.hoveredSlot) {
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x80FFFFFF);
        }
        ItemStack icon = displayed;
        GenericStack unwrapped = GenericStack.unwrapItemStack(displayed);
        if (unwrapped != null && unwrapped.what() instanceof AEItemKey key) {
            icon = key.getReadOnlyStack();
        }
        graphics.renderItem(icon, slot.x, slot.y);
    }

    private void drawCount(GuiGraphics graphics, String text, int slotX, int slotY) {
        float scale = 0.65f;
        float width = this.font.width(text) * scale;
        float x = slotX + 16.0f - width;
        float y = slotY + 10.0f;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 300.0f);
        graphics.pose().scale(scale, scale, 1.0f);
        graphics.drawString(this.font, text, 0, 0, 0xFFFFFF, true);
        graphics.pose().popPose();
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        ItemStack icon = stack;
        if (GenericStack.isWrapped(stack)) {
            GenericStack unwrapped = GenericStack.unwrapItemStack(stack);
            if (unwrapped != null && unwrapped.what() instanceof AEItemKey key) {
                icon = key.getReadOnlyStack();
            }
        }
        List<Component> lines = new ArrayList<>(super.getTooltipFromContainerItem(icon));
        if (this.hoveredSlot instanceof LargeStackAppEngSlot bigSlot) {
            long amount = bigSlot.getDisplayedAmount();
            if (amount > 1L) {
                lines.add(Component.translatable("gui.ae2lt_compact.count", amount));
            }
        }
        return lines;
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    private void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        int relativeX = mouseX - this.leftPos;
        int relativeY = mouseY - this.topPos;

        if (relativeX >= 116 && relativeX < 122 && relativeY >= 30 && relativeY < 48) {
            graphics.renderTooltip(this.font,
                    Component.translatable("ae2lt.gui.tesla_coil.energy.tooltip",
                            Long.toString(this.menu.storedEnergy),
                            Long.toString(this.menu.getEnergyCapacity())),
                    mouseX, mouseY);
            return;
        }

        if (relativeX >= 112 && relativeX < 176 && relativeY >= 50 && relativeY < 72) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("ae2lt.gui.lightning_status.title"));
            lines.add(Component.translatable("ae2lt.gui.status.label", this.menu.getStatusMessage()));
            lines.add(Component.translatable("ae2lt.gui.progress.label",
                    Math.round(this.menu.getProgress() * 100.0)));
            lines.add(Component.translatable("ae2lt.gui.energy.label",
                    this.menu.storedEnergy, this.menu.getEnergyCapacity()));
            lines.add(Component.translatable("ae2lt.gui.lightning_status.high_voltage",
                    this.menu.highVoltageAvailable));
            lines.add(Component.translatable("ae2lt.gui.lightning_status.extreme_high_voltage",
                    this.menu.extremeHighVoltageAvailable));
            lines.add(Component.translatable("ae2lt.gui.tesla_coil.matrix.label",
                    Component.translatable(this.menu.matrixInstalled
                            ? "ae2lt.gui.tesla_coil.matrix.installed"
                            : "ae2lt.gui.tesla_coil.matrix.missing")));
            graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            return;
        }

        if (this.hoveredSlot == this.menu.getSlot(2) && !this.hoveredSlot.hasItem()) {
            graphics.renderTooltip(this.font,
                    Component.translatable("gui.ae2lt_compact.upgrade.available"),
                    mouseX, mouseY);
        } else if (this.hoveredSlot == this.menu.getSlot(3) && !this.hoveredSlot.hasItem()) {
            graphics.renderTooltip(this.font,
                    Component.translatable("gui.ae2lt_compact.upgrade.crystal.available"),
                    mouseX, mouseY);
        }
    }

    private static String formatCount(long value) {
        if (value >= 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.1fB", value / 1_000_000_000.0);
        }
        if (value >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
        }
        if (value >= 1_000L) {
            return String.format(Locale.ROOT, "%.1fK", value / 1_000.0);
        }
        return Long.toString(value);
    }
}
