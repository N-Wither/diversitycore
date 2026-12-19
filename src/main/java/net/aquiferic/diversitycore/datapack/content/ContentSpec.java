package net.aquiferic.diversitycore.datapack.content;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.aquiferic.diversitycore.api.registry.TagValidator;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 只在注册表冻结前解析。所有输入先验证，成功后再创建注册项。 */
record ContentSpec(Identifier id, Component name, List<Component> lore, int stack, int durability,
                   Rarity rarity, boolean fireproof, boolean glint, Optional<FoodProperties> food,
                   Optional<Identifier> texture, Identifier model, Identifier tab, boolean visible,
                   Optional<BlockSpec> block, JsonObject components, boolean handheld, Identifier itemModel) {
    private static final Map<String, SoundType> SOUNDS = Map.of(
        "stone", SoundType.STONE, "wood", SoundType.WOOD, "wool", SoundType.WOOL,
        "glass", SoundType.GLASS, "metal", SoundType.METAL, "grass", SoundType.GRASS,
        "sand", SoundType.SAND, "gravel", SoundType.GRAVEL);

    static ContentSpec parse(Identifier id, boolean isBlock, JsonObject json) {
        TagValidator.parse(id.toString());
        if (id.getNamespace().equals("minecraft") || id.getNamespace().equals("diversitycore")) {
            throw new IllegalArgumentException("Use your own namespace and a nonempty ID");
        }
        var fields = new Fields(json.deepCopy());
        fields.required("schema", Codec.intRange(1, 1));
        var name = fields.required("name", ComponentSerialization.CODEC);
        var lore = fields.get("lore", ComponentSerialization.CODEC.listOf(0, 32), List.of());
        int durability = fields.get("durability", Codec.intRange(1, 1000000), 0);
        int stack = fields.get("max_stack_size", Codec.intRange(1, 99), durability > 0 ? 1 : 64);
        if (durability > 0 && (stack != 1 || isBlock)) throw new IllegalArgumentException("Durability requires an unstackable item");
        var food = Optional.<FoodProperties>empty();
        if (fields.json.has("food")) {
            if (isBlock || durability > 0) throw new IllegalArgumentException("Food cannot be a block or damageable");
            var f = new Fields(fields.json.remove("food").getAsJsonObject());
            var builder = new FoodProperties.Builder().nutrition(f.required("nutrition", Codec.intRange(0, 100)))
                .saturationModifier(f.get("saturation_modifier", Codec.floatRange(0, 10), 0.6F));
            if (f.get("always_edible", Codec.BOOL, false)) builder.alwaysEdible();
            f.finish();
            food = Optional.of(builder.build());
        }
        if (fields.json.has("model") && fields.json.has("texture")) {
            throw new IllegalArgumentException("Choose either model or texture");
        }
        var texture = fields.json.has("model") ? Optional.<Identifier>empty()
            : Optional.of(fields.required("texture", Identifier.CODEC));
        var model = fields.get("model", Identifier.CODEC, id.withPrefix(isBlock ? "block/" : "item/"));
        boolean handheld = !isBlock && texture.isPresent() && fields.get("handheld", Codec.BOOL, false);
        var itemModel = isBlock ? fields.get("item_model", Identifier.CODEC, model) : model;
        TagValidator.parse(model.toString());
        TagValidator.parse(itemModel.toString());
        texture.ifPresent(value -> TagValidator.parse(value.toString()));
        var spec = new ContentSpec(id, name, lore, stack, durability,
            fields.get("rarity", Rarity.CODEC, Rarity.COMMON), fields.get("fire_resistant", Codec.BOOL, false),
            fields.get("glint", Codec.BOOL, false), food, texture, model,
            fields.get("creative_tab", Identifier.CODEC, Identifier.parse("diversitycore:example_tab")),
            fields.get("visible", Codec.BOOL, true), isBlock ? Optional.of(BlockSpec.parse(fields)) : Optional.empty(),
            fields.json.has("components") ? fields.json.remove("components").getAsJsonObject() : new JsonObject(),
            handheld, itemModel);
        fields.finish();
        if (texture.isPresent() && isBlock && texture.get().getPath().startsWith("item/")) {
            throw new IllegalArgumentException("Block textures must use the block atlas, for example namespace:block/texture");
        }
        return spec;
    }

    Item.Properties itemProperties(Item.Properties properties) {
        properties.stacksTo(stack).rarity(rarity);
        if (!lore.isEmpty()) properties.component(DataComponents.LORE, new ItemLore(lore));
        if (glint) properties.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        if (fireproof) properties.fireResistant();
        if (durability > 0) properties.durability(durability);
        food.ifPresent(properties::food);
        return properties;
    }

    void bind(DataComponentMap.Builder builder, HolderLookup.Provider context) {
        builder.set(DataComponents.ITEM_NAME, name);
        if (!components.isEmpty()) {
            var extra = DataComponentMap.CODEC.parse(
                context.createSerializationContext(JsonOps.INSTANCE), components).getOrThrow(
                    error -> new IllegalArgumentException("Invalid components for " + id + ": " + error));
            for (var key : List.of(DataComponents.MAX_STACK_SIZE, DataComponents.MAX_DAMAGE, DataComponents.DAMAGE,
                DataComponents.ITEM_MODEL, DataComponents.ITEM_NAME)) {
                if (extra.has(key)) throw new IllegalArgumentException("Reserved component " + key + " in " + id);
            }
            builder.addAll(extra);
        }
    }

    record BlockSpec(float hardness, float resistance, float friction, float speed, float jump,
                     SoundType sound, int light, boolean collision, boolean occlusion,
                     boolean tool, boolean facing, boolean drops, List<List<Float>> boxes) {
        static BlockSpec parse(Fields fields) {
            var boxes = fields.get("boxes", Codec.floatRange(0, 16).listOf(6, 6).listOf(1, 32), List.<List<Float>>of());
            for (var box : boxes) {
                for (int i = 0; i < 3; i++) {
                    if (box.get(i) >= box.get(i + 3)) throw new IllegalArgumentException("Empty or reversed box " + box);
                }
            }
            var sound = fields.get("sound", Codec.STRING, "stone");
            if (!SOUNDS.containsKey(sound)) throw new IllegalArgumentException("Unknown sound " + sound);
            boolean collision = fields.get("collision", Codec.BOOL, true);
            return new BlockSpec(fields.get("hardness", Codec.floatRange(0, 100000), 1.5F),
                fields.get("resistance", Codec.floatRange(0, 3600000), 6F),
                fields.get("friction", Codec.floatRange(0, 1), 0.6F),
                fields.get("speed_factor", Codec.floatRange(0, 4), 1F),
                fields.get("jump_factor", Codec.floatRange(0, 4), 1F),
                SOUNDS.get(sound), fields.get("light", Codec.intRange(0, 15), 0), collision,
                fields.get("occlusion", Codec.BOOL, collision && boxes.isEmpty()),
                fields.get("requires_tool", Codec.BOOL, false), fields.get("horizontal_facing", Codec.BOOL, false),
                fields.get("drops_self", Codec.BOOL, true), boxes);
        }

        BlockBehaviour.Properties properties(BlockBehaviour.Properties properties) {
            properties.strength(hardness, resistance).friction(friction).speedFactor(speed)
                .jumpFactor(jump).sound(sound).lightLevel(state -> light);
            if (!collision) properties.noCollision();
            if (!occlusion) properties.noOcclusion();
            if (tool) properties.requiresCorrectToolForDrops();
            return properties;
        }

        VoxelShape shape() {
            if (boxes.isEmpty()) return Shapes.block();
            var shape = Shapes.empty();
            for (var b : boxes) {
                shape = Shapes.or(shape, Block.box(b.get(0), b.get(1), b.get(2), b.get(3), b.get(4), b.get(5)));
            }
            return shape;
        }
    }

    private record Fields(JsonObject json) {
        <T> T required(String key, Codec<T> codec) {
            if (!json.has(key)) throw new IllegalArgumentException("Missing " + key);
            var value = json.remove(key);
            if (List.of("schema", "max_stack_size", "durability", "nutrition", "light").contains(key)) {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                    throw new IllegalArgumentException(key + " must be an integer");
                }
                try {
                    value.getAsBigDecimal().intValueExact();
                } catch (ArithmeticException error) {
                    throw new IllegalArgumentException(key + " must be an integer", error);
                }
            }
            if (codec == Codec.BOOL && (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())) {
                throw new IllegalArgumentException(key + " must be true or false");
            }
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                && !Double.isFinite(value.getAsDouble())) throw new IllegalArgumentException(key + " must be finite");
            return codec.parse(JsonOps.INSTANCE, value).getOrThrow(message -> new IllegalArgumentException(key + ": " + message));
        }

        <T> T get(String key, Codec<T> codec, T fallback) {
            return json.has(key) ? required(key, codec) : fallback;
        }

        void finish() {
            if (!json.isEmpty()) throw new IllegalArgumentException("Unknown fields " + json.keySet());
        }
    }
}
