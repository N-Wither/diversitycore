package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 每个阶段用响应式行为树选择本 tick 可用的目标。位掩码对应 goals 数组下标。 */
public record BehaviorProgram(String initial, Map<String, Phase> phases) {
    private static final Codec<String> NAME = Codec.string(1, 64);

    public record Inputs(float health, boolean day, boolean water, boolean target, int ticks) {}

    public record Condition(float min, float max, int after, Optional<Boolean> day,
                            Optional<Boolean> water, Optional<Boolean> target) {
        static final Condition ALWAYS = new Condition(0, 1, 0, Optional.empty(), Optional.empty(), Optional.empty());
        static final Codec<Condition> CODEC = RecordCodecBuilder.<Condition>create(b -> b.group(
            Codec.floatRange(0, 1).optionalFieldOf("min_health", 0F).forGetter(Condition::min),
            Codec.floatRange(0, 1).optionalFieldOf("max_health", 1F).forGetter(Condition::max),
            Codec.intRange(0, 1200000).optionalFieldOf("after_ticks", 0).forGetter(Condition::after),
            Codec.BOOL.optionalFieldOf("day").forGetter(Condition::day),
            Codec.BOOL.optionalFieldOf("water").forGetter(Condition::water),
            Codec.BOOL.optionalFieldOf("target").forGetter(Condition::target)
        ).apply(b, Condition::new)).validate(c -> c.min <= c.max ? DataResult.success(c)
            : DataResult.error(() -> "Inverted health range"));

        boolean matches(Inputs i) {
            return i.health >= min && i.health <= max && i.ticks >= after
                && day.orElse(i.day) == i.day && water.orElse(i.water) == i.water && target.orElse(i.target) == i.target;
        }
    }

    public record Node(String type, Condition when, Optional<Integer> goal, List<Node> children) {
        static Codec<Node> codec(int depth) {
            if (depth == 0) {
                return Codec.STRING.flatXmap(value -> DataResult.error(() -> "Tree exceeds eight levels"),
                    value -> DataResult.error(() -> "Tree exceeds eight levels"));
            }
            var children = codec(depth - 1).listOf(1, 16);
            return RecordCodecBuilder.create(b -> b.group(
                NAME.fieldOf("type").forGetter(Node::type),
                Condition.CODEC.optionalFieldOf("when", Condition.ALWAYS).forGetter(Node::when),
                Codec.intRange(0, 15).optionalFieldOf("goal").forGetter(Node::goal),
                children.optionalFieldOf("children", List.of()).forGetter(Node::children)
            ).apply(b, Node::new));
        }

        boolean valid(int count) {
            return switch (type) {
                case "goal" -> goal.isPresent() && goal.get() < count && children.isEmpty();
                case "condition" -> goal.isEmpty() && children.isEmpty();
                case "selector", "sequence" -> goal.isEmpty() && !children.isEmpty()
                    && children.stream().allMatch(child -> child.valid(count));
                default -> false;
            };
        }

        public int evaluate(Inputs input) {
            if (!when.matches(input)) return -1;
            if (goal.isPresent()) return 1 << goal.get();
            int enabled = 0;
            for (var child : children) {
                int result = child.evaluate(input);
                if (type.equals("selector")) {
                    if (result >= 0) return result;
                } else {
                    if (result < 0) return -1;
                    enabled |= result;
                }
            }
            return type.equals("selector") ? -1 : enabled;
        }
    }

    public record Transition(String to, Condition when) {
        static final Codec<Transition> CODEC = RecordCodecBuilder.create(b -> b.group(
            NAME.fieldOf("to").forGetter(Transition::to),
            Condition.CODEC.fieldOf("when").forGetter(Transition::when)
        ).apply(b, Transition::new));
    }

    public record Phase(Node tree, List<Transition> transitions) {
        static final Codec<Phase> CODEC = RecordCodecBuilder.create(b -> b.group(
            Node.codec(8).fieldOf("tree").forGetter(Phase::tree),
            Transition.CODEC.listOf(0, 32).optionalFieldOf("transitions", List.of()).forGetter(Phase::transitions)
        ).apply(b, Phase::new));

        public String next(String current, Inputs input) {
            for (var transition : transitions) if (transition.when.matches(input)) return transition.to;
            return current;
        }
    }

    public static final Codec<BehaviorProgram> CODEC = RecordCodecBuilder.create(b -> b.group(
        NAME.fieldOf("initial").forGetter(BehaviorProgram::initial),
        Codec.unboundedMap(NAME, Phase.CODEC).fieldOf("phases").forGetter(BehaviorProgram::phases)
    ).apply(b, BehaviorProgram::new));

    boolean valid(int count) {
        return phases.size() <= 32 && phases.containsKey(initial) && phases.values().stream().allMatch(phase ->
            phase.tree.valid(count) && phase.transitions.stream().allMatch(t -> phases.containsKey(t.to)));
    }
}
