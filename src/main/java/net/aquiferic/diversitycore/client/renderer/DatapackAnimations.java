package net.aquiferic.diversitycore.client.renderer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.datapack.DefinitionJson;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;

public final class DatapackAnimations extends SimplePreparableReloadListener<Map<Identifier, DatapackAnimations.Controller>> {
    public static final DatapackAnimations INSTANCE = new DatapackAnimations();
    private static final FileToIdConverter FILES = FileToIdConverter.json("diversitycore/entity_animations");
    private static final List<String> STATES = List.of("idle", "walk", "run", "attack", "hurt", "death", "jump", "swim", "fly");
    private Map<Identifier, Controller> controllers = Map.of();

    record Frame(float time, DatapackModels.Vector translation, DatapackModels.Vector rotation, DatapackModels.Vector scale) {
        static final Codec<Frame> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.floatRange(0, 120).fieldOf("time").forGetter(Frame::time),
            DatapackModels.Vector.CODEC.optionalFieldOf("translation", DatapackModels.Vector.ZERO).forGetter(Frame::translation),
            DatapackModels.Vector.CODEC.optionalFieldOf("rotation", DatapackModels.Vector.ZERO).forGetter(Frame::rotation),
            DatapackModels.Vector.CODEC.optionalFieldOf("scale", DatapackModels.Vector.ONE).forGetter(Frame::scale)
        ).apply(builder, Frame::new));
    }

    record Clip(float duration, boolean loop, float speed, Map<String, List<Frame>> tracks) {
        static final Codec<Clip> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.floatRange(0.01F, 120).fieldOf("duration").forGetter(Clip::duration),
            Codec.BOOL.optionalFieldOf("loop", false).forGetter(Clip::loop),
            Codec.floatRange(0.01F, 16).optionalFieldOf("speed", 1F).forGetter(Clip::speed),
            Codec.unboundedMap(Codec.STRING, Frame.CODEC.listOf(1, 256)).fieldOf("tracks").forGetter(Clip::tracks)
        ).apply(builder, Clip::new));

        void validate() {
            if (tracks.size() > 128) throw new IllegalArgumentException("Too many bone tracks");
            tracks.forEach((bone, frames) -> {
                float previous = -1;
                for (var frame : frames) {
                    if (frame.time <= previous || frame.time > duration ||
                        frame.scale.x() <= 0 || frame.scale.y() <= 0 || frame.scale.z() <= 0) {
                        throw new IllegalArgumentException("Invalid keyframe time or scale in " + bone);
                    }
                    previous = frame.time;
                }
            });
        }

        boolean playing(float ticks) {
            return ticks >= 0 && (loop || ticks * speed / 20 <= duration);
        }

        void apply(Map<String, ModelPart> bones, float ticks, float weight) {
            apply(bones, ticks, weight, List.of());
        }

        void apply(Map<String, ModelPart> bones, float ticks, float weight, List<String> mask) {
            float time = ticks * speed / 20;
            time = loop ? time % duration : Math.min(duration, time);
            for (var track : tracks.entrySet()) {
                if (!mask.isEmpty() && !mask.contains(track.getKey())) continue;
                var bone = bones.get(track.getKey());
                if (bone == null) continue;
                var frames = track.getValue();
                int next = 1;
                while (next < frames.size() && frames.get(next).time <= time) next++;
                var from = frames.get(next - 1);
                var to = next < frames.size() ? frames.get(next) : from;
                float t = from == to ? 0 : Mth.clamp((time - from.time) / (to.time - from.time), 0, 1);
                bone.x += weight * Mth.lerp(t, from.translation.x(), to.translation.x());
                bone.y += weight * Mth.lerp(t, from.translation.y(), to.translation.y());
                bone.z += weight * Mth.lerp(t, from.translation.z(), to.translation.z());
                bone.xRot += weight * DatapackModels.radians(Mth.lerp(t, from.rotation.x(), to.rotation.x()));
                bone.yRot += weight * DatapackModels.radians(Mth.lerp(t, from.rotation.y(), to.rotation.y()));
                bone.zRot += weight * DatapackModels.radians(Mth.lerp(t, from.rotation.z(), to.rotation.z()));
                var initial = bone.getInitialPose();
                bone.xScale += initial.xScale() * weight * (Mth.lerp(t, from.scale.x(), to.scale.x()) - 1);
                bone.yScale += initial.yScale() * weight * (Mth.lerp(t, from.scale.y(), to.scale.y()) - 1);
                bone.zScale += initial.zScale() * weight * (Mth.lerp(t, from.scale.z(), to.scale.z()) - 1);
            }
        }
    }

    public record MotionRule(String condition, String clip, float minSpeed, float maxSpeed) {
        static final Codec<MotionRule> CODEC = RecordCodecBuilder.<MotionRule>create(builder -> builder.group(
            Codec.stringResolver(java.util.function.Function.identity(),
                key -> List.of("always", "swim", "fly", "jump", "ground").contains(key) ? key : null)
                .fieldOf("when").forGetter(MotionRule::condition),
            Codec.string(1, 64).fieldOf("clip").forGetter(MotionRule::clip),
            Codec.floatRange(0, 16).optionalFieldOf("min_speed", 0F).forGetter(MotionRule::minSpeed),
            Codec.floatRange(0, 16).optionalFieldOf("max_speed", 16F).forGetter(MotionRule::maxSpeed)
        ).apply(builder, MotionRule::new)).validate(rule -> rule.minSpeed <= rule.maxSpeed
            ? com.mojang.serialization.DataResult.success(rule)
            : com.mojang.serialization.DataResult.error(() -> "Inverted motion speed range"));

        boolean matches(DatapackMobRenderer.State state) {
            if (state.walkAnimationSpeed < minSpeed || state.walkAnimationSpeed > maxSpeed) return false;
            return switch (condition) {
                case "swim" -> state.isInWater;
                case "fly" -> state.flying;
                case "jump" -> state.jumping;
                case "ground" -> state.grounded && !state.isInWater;
                default -> true;
            };
        }
    }

    public record Layer(String clip, String phase, List<String> bones, float weight) {
        static final Codec<Layer> CODEC = RecordCodecBuilder.create(b -> b.group(
            Codec.string(1, 64).fieldOf("clip").forGetter(Layer::clip),
            Codec.string(0, 64).optionalFieldOf("phase", "").forGetter(Layer::phase),
            Codec.string(1, 64).listOf(1, 128).fieldOf("bones").forGetter(Layer::bones),
            Codec.floatRange(0, 1).optionalFieldOf("weight", 1F).forGetter(Layer::weight)
        ).apply(b, Layer::new));
    }

    public record Controller(Map<String, Clip> clips, float walkBlendSpeed, float runThreshold, List<MotionRule> rules,
                             List<Layer> layers, float transitionTicks) {
        public Controller(Map<String, Clip> clips, float walkBlendSpeed, float runThreshold) {
            this(clips, walkBlendSpeed, runThreshold, List.of(), List.of(), 0);
        }

        static final Codec<Controller> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.intRange(1, 1).fieldOf("schema").forGetter(controller -> 1),
            Codec.unboundedMap(Codec.STRING, Clip.CODEC).fieldOf("states").forGetter(Controller::clips),
            Codec.floatRange(0.01F, 1).optionalFieldOf("walk_blend_speed", 0.15F).forGetter(Controller::walkBlendSpeed),
            Codec.floatRange(0.01F, 1).optionalFieldOf("run_threshold", 0.6F).forGetter(Controller::runThreshold),
            MotionRule.CODEC.listOf(0, 32).optionalFieldOf("rules", List.of()).forGetter(Controller::rules),
            Layer.CODEC.listOf(0, 16).optionalFieldOf("layers", List.of()).forGetter(Controller::layers),
            Codec.floatRange(0, 100).optionalFieldOf("transition_ticks", 0F).forGetter(Controller::transitionTicks)
        ).apply(builder, (schema, clips, blend, threshold, rules, layers, ticks) ->
            new Controller(clips, blend, threshold, rules, layers, ticks)));

        void apply(Map<String, ModelPart> bones, DatapackMobRenderer.State state) {
            if (state.previousClip != null && state.fade < 1) {
                apply(state.previousClip, bones, state.previousTime, 1 - state.fade);
            }
            basePose(bones, state);
            for (var layer : layers) {
                if (layer.phase.isEmpty() || layer.phase.equals(state.phase)) {
                    clips.get(layer.clip).apply(bones, state.ageInTicks, layer.weight, layer.bones);
                }
            }
        }

        float time(String special, DatapackMobRenderer.State state) {
            return switch (special) {
                case "death" -> deathAnimationTime(state.deathTime);
                case "hurt" -> state.hurtTicks;
                case "attack" -> state.attackTicks;
                default -> state.ageInTicks;
            };
        }

        private void basePose(Map<String, ModelPart> bones, DatapackMobRenderer.State state) {
            String special = specialState(state);
            if (special != null) {
                apply(special, bones, time(special, state), state.fade);
                return;
            }
            String moving = movementState(state);
            float movement = clips.containsKey(moving) ? Mth.clamp(state.walkAnimationSpeed / walkBlendSpeed, 0, 1) : 0;
            apply("idle", bones, state.ageInTicks, (1 - movement) * state.fade);
            apply(moving, bones, state.ageInTicks, movement * state.fade);
        }

        String specialState(DatapackMobRenderer.State state) {
            if (state.deathTime > 0 && clips.containsKey("death")) return "death";
            if (active("hurt", state.hurtTicks)) return "hurt";
            if (active("attack", state.attackTicks)) return "attack";
            for (var rule : rules) {
                if (rule.matches(state)) return rule.clip();
            }
            if (state.isInWater && clips.containsKey("swim")) return "swim";
            if (state.flying && clips.containsKey("fly")) return "fly";
            if (state.jumping && clips.containsKey("jump")) return "jump";
            return null;
        }

        String movementState(DatapackMobRenderer.State state) {
            return state.walkAnimationSpeed >= runThreshold && clips.containsKey("run") ? "run" : "walk";
        }

        private float deathAnimationTime(float deathTicks) {
            var clip = clips.get("death");
            // 原版在第 20 tick 移除实体，让较长的死亡动画在此前播完。
            return deathTicks * Math.max(1, clip.duration * 20 / (clip.speed * 19));
        }

        private boolean active(String name, float ticks) {
            var clip = clips.get(name);
            return clip != null && clip.playing(ticks);
        }

        private void apply(String name, Map<String, ModelPart> bones, float ticks, float weight) {
            var clip = clips.get(name);
            if (clip != null && weight > 0) clip.apply(bones, ticks, weight);
        }
    }

    @Override
    protected Map<Identifier, Controller> prepare(ResourceManager manager, ProfilerFiller profiler) {
        var loaded = new HashMap<Identifier, Controller>();
        FILES.listMatchingResources(manager).forEach((file, resource) -> {
            try {
                var controller = decode(DefinitionJson.read(resource));
                loaded.put(FILES.fileToId(file), controller);
            } catch (java.io.IOException | RuntimeException error) {
                DiversityCore.LOGGER.warn("Could not load entity animations {} from {}: {}", file,
                    resource.sourcePackId(), error.getMessage());
            }
        });
        return Map.copyOf(loaded);
    }

    @Override
    protected void apply(Map<Identifier, Controller> loaded, ResourceManager manager, ProfilerFiller profiler) {
        controllers = loaded;
    }

    static Controller decode(com.google.gson.JsonElement json) {
        var controller = Controller.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        for (var rule : controller.rules) {
            if (!controller.clips.containsKey(rule.clip) || List.of("death", "attack", "hurt").contains(rule.clip)) {
                throw new IllegalArgumentException("Invalid movement clip " + rule.clip);
            }
        }
        for (var layer : controller.layers) {
            if (!controller.clips.containsKey(layer.clip)) throw new IllegalArgumentException("Missing layer " + layer.clip);
        }
        controller.clips.forEach((state, clip) -> {
            if (!STATES.contains(state) && controller.rules.stream().noneMatch(rule -> rule.clip.equals(state))
                && controller.layers.stream().noneMatch(layer -> layer.clip.equals(state))) throw new IllegalArgumentException("Unknown animation state " + state);
            if ((state.equals("attack") || state.equals("hurt") || state.equals("death")) && clip.loop) {
                throw new IllegalArgumentException(state + " must be a one-shot");
            }
            clip.validate();
        });
        return controller;
    }

    static final Map<Identifier, Controller> SERVER = new HashMap<>();

    public Controller find(Identifier id) {
        return id == null ? null : SERVER.getOrDefault(id, controllers.get(id));
    }
}
