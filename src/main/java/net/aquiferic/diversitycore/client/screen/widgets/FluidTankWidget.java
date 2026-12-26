package net.aquiferic.diversitycore.client.screen.widgets;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;

import net.aquiferic.diversitycore.client.screen.GuiDrawing;
import net.aquiferic.diversitycore.client.screen.GuiSprites;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.fluids.FluidStack;

/** Draws a menu-relative tank and sends its paired fill and drain buttons to the server. */
public record FluidTankWidget(int x, int y, int width, int height, int capacity, int fillButtonId, Frame frame) {
    public FluidTankWidget(int x, int y, int width, int height, int capacity, int fillButtonId) {
        this(x, y, width, height, capacity, fillButtonId, (graphics, left, top, w, h) ->
            GuiDrawing.drawStretchedNineSlice(graphics, GuiSprites.FLUID_GAUGE, left, top, w, h));
    }

    public FluidTankWidget {
        if (width <= 2 || height <= 2 || capacity <= 0) {
            throw new IllegalArgumentException("Fluid tank requires a positive interior and capacity");
        }
    }

    @FunctionalInterface
    public interface Frame {
        void draw(GuiGraphicsExtractor graphics, int x, int y, int width, int height);
    }

    public void extract(GuiGraphicsExtractor graphics, int left, int top, FluidStack fluid, int mouseX, int mouseY) {
        int drawX = left + x;
        int drawY = top + y;
        frame.draw(graphics, drawX, drawY, width, height);
        if (!fluid.isEmpty()) {
            var model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.getFluid().defaultFluidState());
            var tint = model.fluidTintSource();
            int color = tint == null ? -1 : ARGB.opaque(tint.colorAsStack(fluid));
            int fillHeight = (int) Math.ceil((height - 2) * (Math.min(fluid.getAmount(), capacity) / (double) capacity));
            int bottom = drawY + height - 1;
            int tileSize = width - 2;
            graphics.enableScissor(drawX + 1, bottom - fillHeight, drawX + width - 1, bottom);
            for (int dy = 0; dy < fillHeight; dy += tileSize) {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, model.stillMaterial().sprite(),
                    drawX + 1, bottom - dy - tileSize, tileSize, tileSize, color);
            }
            graphics.disableScissor();
        }
        if (isHovered(left, top, mouseX, mouseY)) {
            graphics.fill(drawX + 1, drawY + 1, drawX + width - 1, drawY + height - 1, 0x35ffffff);
        }
    }

    public boolean extractTooltip(GuiGraphicsExtractor graphics, int left, int top, FluidStack fluid, int mouseX, int mouseY) {
        if (!isHovered(left, top, mouseX, mouseY)) return false;
        var name = fluid.isEmpty() ? Component.translatable("gui.diversitycore.fluid_tank.empty") : fluid.getHoverName();
        graphics.setComponentTooltipForNextFrame(Minecraft.getInstance().font, List.of(name,
            Component.translatable("gui.diversitycore.fluid_tank.amount", fluid.getAmount())), mouseX, mouseY);
        return true;
    }

    public boolean mouseClicked(MouseButtonEvent event, int left, int top, AbstractContainerMenu menu) {
        if (!isHovered(left, top, event.x(), event.y())) return false;
        int buttonId = switch (event.button()) {
            case InputConstants.MOUSE_BUTTON_LEFT -> fillButtonId;
            case InputConstants.MOUSE_BUTTON_RIGHT -> fillButtonId + 1;
            default -> -1;
        };
        if (buttonId < 0) return false;
        var gameMode = Minecraft.getInstance().gameMode;
        if (!menu.getCarried().isEmpty() && gameMode != null) {
            gameMode.handleInventoryButtonClick(menu.containerId, buttonId);
        }
        return true;
    }

    private boolean isHovered(int left, int top, double mouseX, double mouseY) {
        return mouseX >= left + x - 1 && mouseX < left + x + width + 1
            && mouseY >= top + y - 1 && mouseY < top + y + height + 1;
    }
}
