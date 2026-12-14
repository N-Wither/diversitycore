package net.aquiferic.diversitycore.verification;

import net.aquiferic.diversitycore.client.renderer.DatapackModels;
import net.aquiferic.diversitycore.client.renderer.DatapackAnimations;
import net.aquiferic.diversitycore.client.renderer.DatapackMobRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "diversitycore_verification", value = Dist.CLIENT)
public final class DatapackRenderVerification {
    private static boolean verified;
    private static int bookTicks;
    @SubscribeEvent
    public static void loaded(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("diversitycore.verifyDatapackRendering")) return;
        var client = Minecraft.getInstance();
        if (!client.isGameLoadFinished()) return;
        if (verified) {
            if (++bookTicks < 10) return;
            if (!(client.gui.screen() instanceof net.aquiferic.diversitycore.client.screen.GuidebookScreen book)
                || book.children().size() < 5) throw new AssertionError("Guidebook screen did not open or build controls");
            System.out.println("Guidebook screen opened and drew in the graphical client");
            client.stop();
            return;
        }
        var id = Identifier.fromNamespaceAndPath("diversitycore_render_fixture", "forest_spirit");
        var model = DatapackModels.INSTANCE.find(id);
        var animation = DatapackAnimations.INSTANCE.find(id);
        if (model == null || animation == null) throw new AssertionError("Example model or controller missing");
        var ray = id.withPath("lantern_ray");
        var rayModel = DatapackModels.INSTANCE.find(ray);
        if (rayModel == null || rayModel == model || !rayModel.root().getChild("body").hasChild("port_fin")
            || DatapackAnimations.INSTANCE.find(ray) == null) {
            throw new AssertionError("Second entity assets did not load independently");
        }
        var texture = id.withPath("textures/entity/forest_spirit.png");
        if (client.getResourceManager().getResource(texture).isEmpty()) throw new AssertionError("Example texture missing");
        var state = new DatapackMobRenderer.State(animation);
        model.setupAnim(state);
        float original = model.root().getChild("core").getChild("crown").zRot;
        state.ageInTicks = 5;
        model.setupAnim(state);
        float interpolated = model.root().getChild("core").getChild("crown").zRot;
        if (Math.abs(interpolated - original - (float) Math.toRadians(5)) > 0.001F) {
            throw new AssertionError("Idle keyframes did not interpolate the child bone");
        }
        var override = new net.aquiferic.diversitycore.network.EntityVisualPayload(id, """
            {"model":{"schema":1,"texture_width":32,"texture_height":32,
              "bones":[{"name":"orb","pivot":[0,16,0],"cubes":[{"origin":[0,0,0],"size":[2,2,2],"u":0,"v":0}]}]},
             "animations":{"schema":1,"rules":[{"when":"always","min_speed":0.3,"clip":"glide"}],
              "states":{"glide":{"duration":1,"loop":true,"tracks":{"orb":[{"time":0,"rotation":[0,0,30]}]}}}}}
            """);
        DatapackModels.accept(override);
        var orb = DatapackModels.INSTANCE.find(id);
        var glide = new DatapackMobRenderer.State(DatapackAnimations.INSTANCE.find(id));
        if (glide.dominantAnimation() != null) throw new AssertionError("Glide below threshold");
        glide.walkAnimationSpeed = 0.5F;
        orb.setupAnim(glide);
        if (!"glide".equals(glide.dominantAnimation())
            || Math.abs(orb.root().getChild("orb").zRot - Math.toRadians(30)) > 0.001) {
            throw new AssertionError("Server animation rule did not transform the new skeleton");
        }
        DatapackModels.clearServer();
        if (DatapackModels.INSTANCE.find(id) != model || DatapackAnimations.INSTANCE.find(id) != animation) {
            throw new AssertionError("Resource pack fallback after server reset");
        }
        verified = true;
        System.out.println("Datapack geometry, texture resources and animation interpolation verified");
        net.aquiferic.diversitycore.client.screen.GuidebookScreen.open(
            new net.aquiferic.diversitycore.network.GuidebookOpenPayload(id, """
                {
                  "schema":1,"title":"Verification guide","icon":"minecraft:book",
                  "cover":"diversitycore_render_fixture:textures/entity/forest_spirit.png",
                  "chapters":[{"id":"verification:main","title":"Main",
                    "entries":[{"id":"verification:notes","title":"Notes","pages":[{"text":"Client smoke test"}]}]}]
                }
                """));
    }
}
