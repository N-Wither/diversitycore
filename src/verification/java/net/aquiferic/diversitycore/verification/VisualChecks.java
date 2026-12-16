package net.aquiferic.diversitycore.verification;

import net.aquiferic.diversitycore.client.renderer.DatapackMobRenderer;
import net.aquiferic.diversitycore.client.renderer.DatapackAnimations;

/** 对联机收到的 Blockbench 动画做数值验收。 */
public final class VisualChecks {
    private VisualChecks() {}

    public static void verify(DatapackMobRenderer.Geometry model, DatapackAnimations.Controller controller) {
        var state = new DatapackMobRenderer.State(controller);
        state.ageInTicks = 10;
        state.setPoseBlend("panic", "idle", 10, 0.5F);
        state.walkAnimationSpeed = 0.5F;

        model.setupAnim(state);
        var orb = model.root().getChild("orb");
        if (Math.abs(orb.y - 17) > 0.001 || Math.abs(orb.zRot - Math.toRadians(12.5)) > 0.001
            || Math.abs(orb.xScale - 1.225) > 0.001) throw new AssertionError("Incorrect blend or layer");
        state.setPoseBlend("calm", null, 0, 1);
        model.setupAnim(state);
        if (Math.abs(orb.xScale - 1) > 0.001 || Math.abs(orb.y - 18) > 0.001) {
            throw new AssertionError("Inactive layers or previous poses leaked");
        }
    }
}
