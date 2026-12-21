package net.aquiferic.diversitycore.client.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import net.aquiferic.diversitycore.api.datapack.GuidebookStructure;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class GuidebookStructureView {
    private static final String KEY = "screen.diversitycore.guidebook.structure.";
    private record Cell(int x, int y, int z, BlockState state) {}
    private final List<Cell> cells = new ArrayList<>();
    private final GuidebookStructure structure;
    private final int width, previewHeight, columns, height;
    private final Button left, right, down, layerButton, up;
    private List<ItemStack> legend = List.of();
    private int turn;
    private int layer; // Zero means all layers, otherwise numbered from the floor.

    GuidebookStructureView(GuidebookScreen screen, GuidebookStructure structure, int width, int previewHeight) {
        this.structure = structure;
        this.width = width;
        this.previewHeight = previewHeight;
        for (int y = 0; y < structure.height(); y++) {
            for (int z = 0; z < structure.depth(); z++) {
                var row = structure.layers().get(y).get(z);
                for (int x = 0; x < row.length(); x++) {
                    var state = structure.palette().get(String.valueOf(row.charAt(x)));
                    if (state != null && !state.isAir() && !state.is(Blocks.STRUCTURE_VOID)) cells.add(new Cell(x, y, z, state));
                }
            }
        }
        int side = Math.min(21, (width - 8) / 6);
        left = screen.structureButton("←", side, KEY + "left", () -> turn = (turn + 3) % 4);
        right = screen.structureButton("→", side, KEY + "right", () -> turn = (turn + 1) % 4);
        down = screen.structureButton("−", side, KEY + "down", () -> select(layer - 1));
        up = screen.structureButton("+", side, KEY + "up", () -> select(layer + 1));
        layerButton = screen.structureButton("", Math.min(96, width - 4 * side - 8), KEY + "reset", () -> select(0));
        select(0);
        columns = Math.max(1, width / 26);
        height = previewHeight + 24 + Math.ceilDiv(legend.size(), columns) * 20;
    }

    private void select(int next) {
        layer = Math.floorMod(next, structure.height() + 1);
        layerButton.setMessage(layer == 0 ? Component.translatable(KEY + "all")
            : Component.translatable(KEY + "layer", layer, structure.height()));
        var counts = new LinkedHashMap<Item, Integer>();
        for (var cell : cells) {
            if (layer != 0 && layer != cell.y + 1) continue;
            Item item = cell.state.getBlock().asItem();
            if (item != Items.AIR) counts.merge(item, 1, Integer::sum);
        }
        legend = counts.entrySet().stream().map(e -> new ItemStack(e.getKey(), e.getValue())).toList();
    }

    int height() { return height; }

    void position(int x, int y, int top, int bottom) {
        int row = y + previewHeight + 2;
        int start = x + (width - 4 * left.getWidth() - layerButton.getWidth() - 8) / 2;
        for (var button : List.of(left, right, down, layerButton, up)) {
            button.setX(start);
            button.setY(row);
            button.visible = row >= top && button.getBottom() <= bottom;
            start += button.getWidth() + 2;
        }
    }

    void draw(GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        var scissor = graphics.peekScissorStack();
        if (scissor == null || scissor.intersection(new net.minecraft.client.gui.navigation.ScreenRectangle(
                x, y, width, previewHeight)) != null) {
            var models = new HashMap<BlockState, BlockModelRenderState>();
            var visible = new ArrayList<GuidebookStructureRenderer.Cell>();
            var resolver = Minecraft.getInstance().getBlockModelResolver();
            for (var cell : cells) {
                if (layer != 0 && layer != cell.y + 1) continue;
                var model = models.computeIfAbsent(cell.state, state -> {
                    var result = new BlockModelRenderState();
                    resolver.update(result, state, DisplayRenderer.BLOCK_DISPLAY_CONTEXT);
                    return result;
                });
                visible.add(new GuidebookStructureRenderer.Cell(cell.x - structure.width() / 2f,
                    layer == 0 ? cell.y - structure.height() / 2f : -0.5f, cell.z - structure.depth() / 2f, model));
            }
            // All four diagonal views have the same footprint. Tilt further down for a single course.
            float pitch = layer == 0 ? 30 : 60;
            double span = (structure.width() + structure.depth()) / Math.sqrt(2);
            double rise = (layer == 0 ? structure.height() : 1) * Math.cos(Math.toRadians(pitch))
                + span * Math.sin(Math.toRadians(pitch));
            float scale = (float) (0.93 * Math.min(width / span, previewHeight / rise));
            graphics.submitPictureInPictureRenderState(new GuidebookStructureRenderer.State(visible,
                45 + 90 * turn, pitch, scale, x, y, x + width, y + previewHeight, scissor));
        }
        for (int i = 0; i < legend.size(); i++) {
            int rowSize = Math.min(columns, legend.size() - (i / columns) * columns);
            int tx = x + (width - rowSize * 26) / 2 + (i % columns) * 26 + 5;
            GuidebookScreen.drawStack(graphics, legend.get(i), tx, y + previewHeight + 24 + i / columns * 20, mouseX, mouseY);
        }
    }
}
