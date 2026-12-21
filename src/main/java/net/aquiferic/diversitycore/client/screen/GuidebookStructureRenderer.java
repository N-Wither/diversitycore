package net.aquiferic.diversitycore.client.screen;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import org.jspecify.annotations.Nullable;

/** An isolated depth buffer keeps preview geometry out of the page's text and widgets. */
public final class GuidebookStructureRenderer extends PictureInPictureRenderer<GuidebookStructureRenderer.State> {
    record Cell(float x, float y, float z, BlockModelRenderState model) {}

    record State(List<Cell> cells, int yaw, float pitch, float scale, int x0, int y0, int x1, int y1,
                 @Nullable ScreenRectangle scissorArea) implements PictureInPictureRenderState {
        @Override public @Nullable ScreenRectangle bounds() {
            return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
        }
    }

    public static void register(RegisterPictureInPictureRenderersEvent event) {
        event.register(State.class, GuidebookStructureRenderer::new);
    }

    @Override public Class<State> getRenderStateClass() { return State.class; }
    @Override protected String getTextureLabel() { return "guidebook structure"; }
    @Override protected float getTranslateY(int height, int guiScale) { return height / 2f; }

    @Override
    protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        pose.rotateDegrees(Axis.ZP, 180);
        pose.rotateDegrees(Axis.XP, -state.pitch);
        pose.rotateDegrees(Axis.YP, state.yaw);
        for (var cell : state.cells) {
            pose.pushPose();
            pose.translate(cell.x, cell.y, cell.z);
            cell.model.submitMultiLayer(pose, collector, 0xF000F0, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
    }
}
