package net.aquiferic.diversitycore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.aquiferic.diversitycore.api.machine.RedstoneMode;
import net.aquiferic.diversitycore.content.menu.MachineMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final int ENERGY_X = 10;
    private static final int ENERGY_Y = 18;
    private static final int ENERGY_WIDTH = GuiSprites.EMPTY_BAR_VERTICAL.region().width();
    private static final int ENERGY_HEIGHT = 54;
    private static final int ENERGY_BORDER = 1;
    private static final int BURN_X = 81;
    private static final int CONTROL_SIZE = 24;
    private static final int MAIN_TAB_Y = 4;
    private static final int REDSTONE_TAB_Y = 30;
    private static final int MODE_Y = 32;
    private static final String KEY = "gui.diversitycore.machine.";
    private static final RedstoneMode[] MODES = RedstoneMode.values();
    private final ItemStack mainTabIcon;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        mainTabIcon = menu.mainTabIcon();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        int x = leftPos;
        int y = topPos;
        GuiDrawing.drawStretchedNineSlice(graphics, GuiSprites.PANEL, x, y, imageWidth, imageHeight);
        if (menu.redstoneControl()) {
            drawControl(graphics, menu.redstoneTab() ? GuiSprites.TAB_HORIZONTAL : GuiSprites.TAB_HORIZONTAL_ACTIVE,
                mainTabIcon, -CONTROL_SIZE, MAIN_TAB_Y);
            drawControl(graphics, menu.redstoneTab() ? GuiSprites.TAB_HORIZONTAL_ACTIVE : GuiSprites.TAB_HORIZONTAL,
                Items.REDSTONE.getDefaultInstance(), -CONTROL_SIZE, REDSTONE_TAB_Y);
        }
        var firstInventorySlot = menu.getSlot(menu.machineSlots());
        GuiDrawing.drawRegion(graphics, GuiSprites.PLAYER_INVENTORY,
            x + firstInventorySlot.x - 1, y + firstInventorySlot.y - 1);

        if (menu.redstoneTab()) {
            for (var mode : MODES) {
                var sprite = menu.redstoneMode() == mode ? GuiSprites.BUTTON_ACTIVE : GuiSprites.BUTTON;
                drawControl(graphics, sprite, modeIcon(mode), modeX(mode), MODE_Y);
            }
            graphics.text(font, Component.translatable(KEY + (menu.isEnabled() ? "enabled" : "disabled")),
                x + 8, y + 62, 0xFF404040, false);
            return;
        }
        for (int i = 0; i < menu.machineSlots(); i++) {
            var slot = menu.getSlot(i);
            GuiDrawing.drawRegion(graphics, GuiSprites.SLOT, x + slot.x - 1, y + slot.y - 1);
        }
        if (showsEnergy()) drawEnergyBar(graphics, x + ENERGY_X, y - 1 + ENERGY_Y);
        drawGauge(graphics, GuiSprites.BURN_EMPTY, GuiSprites.BURN_FILLED, x + BURN_X, y + burnY(), menu.progress() / 1000.0);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        if (menu.redstoneControl()) {
            if (hoverControl(-CONTROL_SIZE, MAIN_TAB_Y, mouseX, mouseY)) {
                graphics.setTooltipForNextFrame(title, mouseX, mouseY);
            } else if (hoverControl(-CONTROL_SIZE, REDSTONE_TAB_Y, mouseX, mouseY)) {
                graphics.setTooltipForNextFrame(Component.translatable(KEY + "redstone"), mouseX, mouseY);
            }
        }
        if (menu.redstoneTab()) {
            for (var mode : MODES) {
                if (hoverControl(modeX(mode), MODE_Y, mouseX, mouseY)) {
                    graphics.setTooltipForNextFrame(Component.translatable(KEY + "mode." + mode.getSerializedName()),
                        mouseX, mouseY);
                }
            }
            return;
        }
        if (showsEnergy() && isHovering(ENERGY_X, ENERGY_Y, ENERGY_WIDTH, ENERGY_HEIGHT, mouseX, mouseY)) {
            graphics.setTooltipForNextFrame(font, Component.translatable("jade.diversitycore.energy",
                menu.storedEnergy(), menu.energyCapacity()), mouseX, mouseY);
        }
        int burnTicks = menu.remainingBurnTicks();
        var flame = GuiSprites.BURN_EMPTY;
        if (burnTicks >= 0 && isHovering(BURN_X, burnY(), flame.width(), flame.height(), mouseX, mouseY)) {
            graphics.setTooltipForNextFrame(font, Component.translatable("gui.diversitycore.remaining_burn_time",
                burnTicks), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (menu.redstoneControl()) {
            if (hoverControl(-CONTROL_SIZE, MAIN_TAB_Y, event.x(), event.y())
                    || hoverControl(-CONTROL_SIZE, REDSTONE_TAB_Y, event.x(), event.y())) {
                if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                    menu.setRedstoneTab(hoverControl(-CONTROL_SIZE, REDSTONE_TAB_Y, event.x(), event.y()));
                }
                return true;
            }
            if (menu.redstoneTab() && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                for (var mode : MODES) {
                    if (hoverControl(modeX(mode), MODE_Y, event.x(), event.y())) {
                        if (minecraft.gameMode != null) {
                            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, mode.ordinal());
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top)
            && !(menu.redstoneControl() && (hoverControl(-CONTROL_SIZE, MAIN_TAB_Y, mouseX, mouseY)
                || hoverControl(-CONTROL_SIZE, REDSTONE_TAB_Y, mouseX, mouseY)));
    }

    @Override
    protected void slotClicked(@Nullable Slot slot, int slotId, int button, ContainerInput input) {
        if (!menu.redstoneTab() || input != ContainerInput.QUICK_MOVE) {
            super.slotClicked(slot, slotId, button, input);
        }
    }

    private boolean hoverControl(int x, int y, double mouseX, double mouseY) {
        return isHovering(x, y, CONTROL_SIZE, CONTROL_SIZE, mouseX, mouseY);
    }

    private void drawControl(GuiGraphicsExtractor graphics, GuiSprites.NineSlice sprite, ItemStack icon, int x, int y) {
        int left = leftPos + x;
        int top = topPos + y;
        GuiDrawing.drawStretchedNineSlice(graphics, sprite, left, top, CONTROL_SIZE, CONTROL_SIZE);
        graphics.item(icon, left + 4, top + 4);
    }

    private static int modeX(RedstoneMode mode) { return 40 + mode.ordinal() * 36; }

    private static ItemStack modeIcon(RedstoneMode mode) {
        return switch (mode) {
            case DISABLED -> Items.BARRIER.getDefaultInstance();
            case HIGH_SIGNAL -> Items.REDSTONE_TORCH.getDefaultInstance();
            case LOW_SIGNAL -> Items.GUNPOWDER.getDefaultInstance();
        };
    }

    private int burnY() { return menu.machineSlots() == 2 ? 34 : 64; }

    private boolean showsEnergy() {
        return menu.energyEnabled() || menu.energyCapacity() > 0;
    }

    private void drawEnergyBar(GuiGraphicsExtractor graphics, int x, int y) {
        GuiDrawing.drawVerticalBar(graphics, GuiSprites.EMPTY_BAR_VERTICAL, x, y, ENERGY_HEIGHT);
        long capacity = menu.energyCapacity();
        double fraction = capacity == 0 ? 0 : Math.clamp((double) menu.storedEnergy() / capacity, 0, 1);
        int filled = (int) Math.ceil(fraction * (ENERGY_HEIGHT - 2 * ENERGY_BORDER));
        if (filled > 0) {
            int interiorBottom = y + ENERGY_HEIGHT - ENERGY_BORDER;
            graphics.enableScissor(x, interiorBottom - filled, x + ENERGY_WIDTH, interiorBottom);
            GuiDrawing.drawVerticalBar(graphics, GuiSprites.ENERGY_BAR_VERTICAL, x, y, ENERGY_HEIGHT);
            graphics.disableScissor();
        }
    }

    private static void drawGauge(GuiGraphicsExtractor graphics, GuiSprites.Region empty, GuiSprites.Region fill,
            int x, int y, double fraction) {
        GuiDrawing.drawRegion(graphics, empty, x, y);
        int height = (int) Math.ceil(Math.clamp(fraction, 0, 1) * fill.height());
        if (height > 0) {
            int top = fill.height() - height;
            GuiDrawing.drawRegion(graphics, new GuiSprites.Region(fill.x(), fill.y() + top, fill.width(), height), x, y + top);
        }
    }
}
