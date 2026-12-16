package net.aquiferic.diversitycore.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

public final class DatapackMobRenderer extends LivingEntityRenderer<DatapackMob, DatapackMobRenderer.State, DatapackMobRenderer.Geometry> {
    private static final Identifier FALLBACK_TEXTURE =
        Identifier.withDefaultNamespace("textures/block/magenta_glazed_terracotta.png");
    private final Geometry fallback;
    private final java.util.Map<DatapackMob, Transition> transitions = new java.util.WeakHashMap<>();

    private record Transition(DatapackAnimations.Controller controller, String clip, float time,
                              String previous, float previousTime, float start) {}

    private void updateTransition(DatapackMob entity, State state) {
        state.fade = 1;
        state.previousClip = null;
        var controller = state.controller;
        String clip = state.dominantAnimation();
        if (controller == null || controller.transitionTicks() == 0 || clip == null) {
            transitions.remove(entity);
            return;
        }
        var last = transitions.get(entity);
        float now = state.ageInTicks;
        float start = now;
        if (last != null && last.controller == controller) {
            boolean changed = !clip.equals(last.clip);
            start = changed ? now : last.start;
            state.previousClip = changed ? last.clip : last.previous;
            state.previousTime = changed ? last.time : last.previousTime;
            if (state.previousClip != null) {
                state.fade = Math.clamp((now - start) / controller.transitionTicks(), 0F, 1F);
                if (state.fade >= 1) state.previousClip = null;
            }
        }
        transitions.put(entity, new Transition(controller, clip, controller.time(clip, state),
            state.previousClip, state.previousTime, start));
    }
    private long resourceGeneration;
    private net.minecraft.server.packs.resources.ResourceManager resourceManager;
    private final java.util.Map<Identifier, Boolean> availableTextures = new java.util.LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Identifier, Boolean> eldest) {
            return size() > 512;
        }
    };

    public DatapackMobRenderer(EntityRendererProvider.Context context) {
        super(context, fallback(), 0.4F);
        fallback = model;
    }

    private static Geometry fallback() {
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("missing", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-4, 12, -4, 8, 12, 8), PartPose.ZERO);
        return new Geometry(LayerDefinition.create(mesh, 32, 32).bakeRoot(), java.util.Map.of());
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(DatapackMob entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        var geometry = DatapackModels.INSTANCE.find(entity.modelId());
        state.geometry = geometry == null ? fallback : geometry;
        state.controller = DatapackAnimations.INSTANCE.find(entity.animationId());
        state.attackTicks = entity.attackAge(partialTick);
        state.hurtTicks = entity.hurtTime > 0 ? entity.hurtDuration - entity.hurtTime + partialTick : -1;
        state.grounded = entity.onGround();
        state.flying = !entity.onGround() && entity.isNoGravity();
        state.jumping = !entity.onGround() && entity.getDeltaMovement().y > 0.01;
        state.texture = texture(entity.textureId(), entity.modelId());
        state.visualScale = entity.visualScale();
        state.phase = entity.phase();
        updateTransition(entity, state);
    }

    private Identifier texture(Identifier texture, Identifier model) {
        var currentResources = Minecraft.getInstance().getResourceManager();
        if (currentResources != resourceManager || resourceGeneration != DatapackModels.INSTANCE.generation()) {
            resourceManager = currentResources;
            resourceGeneration = DatapackModels.INSTANCE.generation();
            availableTextures.clear();
        }
        if (available(texture)) return texture;
        var fallback = DatapackModels.fallbackTexture(model);
        return available(fallback) ? fallback : FALLBACK_TEXTURE;
    }

    private boolean available(Identifier texture) {
        return texture != null && availableTextures.computeIfAbsent(texture, key ->
            resourceManager.getResource(key).isPresent());
    }

    /** 构建独立的客户端预览状态，无需创建实体实例。 */
    public State preview(net.aquiferic.diversitycore.api.datapack.GuidebookChapter.EntityPreview preview, float ticks) {
        var state = new State(DatapackAnimations.INSTANCE.find(preview.animations()));
        state.entityType = net.aquiferic.diversitycore.datapack.DatapackEntities.CARRIER.get();
        var geometry = DatapackModels.INSTANCE.find(preview.model());
        state.geometry = geometry == null ? fallback : geometry;
        state.texture = texture(preview.texture(), preview.model());
        state.ageInTicks = ticks;
        state.bodyRot = 155;
        state.boundingBoxHeight = preview.height();
        return state;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        model = state.geometry;
        super.submit(state, pose, collector, camera);
    }

    @Override
    protected void scale(State state, PoseStack pose) {
        super.scale(state, pose);
        pose.scale(state.visualScale, state.visualScale, state.visualScale);
    }

    @Override
    protected float getFlipDegrees() {
        return 0;
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return state.texture;
    }

    public static final class Geometry extends EntityModel<State> {
        private final java.util.Map<String, ModelPart> bones;

        Geometry(ModelPart root, java.util.Map<String, ModelPart> bones) {
            super(root);
            this.bones = bones;
        }

        @Override
        public void setupAnim(State state) {
            super.setupAnim(state);
            if (state.controller != null) state.controller.apply(bones, state);
        }
    }

    public static final class State extends LivingEntityRenderState {
        float visualScale = 1F;
        private Geometry geometry;
        DatapackAnimations.Controller controller;
        float attackTicks = -1;
        float hurtTicks = -1;

        public State() {}

        /** 创建可供预览界面使用的动画状态。 */
        public State(DatapackAnimations.Controller controller) {
            this.controller = controller;
        }

        /** 返回当前权重最高的可用动画，缺少对应资源时返回空值。 */
        public String dominantAnimation() {
            if (controller == null) return null;
            String special = controller.specialState(this);
            if (special != null) return special;
            String movement = controller.movementState(this);
            boolean idle = controller.clips().containsKey("idle");
            if (controller.clips().containsKey(movement) && walkAnimationSpeed > 0
                && (!idle || walkAnimationSpeed >= controller.walkBlendSpeed() * 0.5F)) return movement;
            return idle ? "idle" : null;
        }

        /** 指定预览状态的阶段、上一个动作的采样时刻和当前姿势权重。 */
        public void setPoseBlend(String phase, String previousClip, float previousTime, float fade) {
            this.phase = phase;
            this.previousClip = previousClip;
            this.previousTime = previousTime;
            this.fade = Math.clamp(fade, 0F, 1F);
        }

        String phase = "";
        String previousClip;
        float previousTime;
        float fade = 1;
        boolean grounded;
        boolean flying;
        boolean jumping;
        private Identifier texture;
    }
}
