package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.aquiferic.diversitycore.datapack.DatapackEntities;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** 每个逻辑生物共用注册物品，通过组件区分名称、模型和生成目标。 */
public record SpawnEggDefinition(Optional<String> name, Optional<Identifier> model) {
    public static final SpawnEggDefinition DEFAULT = new SpawnEggDefinition(Optional.empty(), Optional.empty());
    public static final Codec<SpawnEggDefinition> CODEC = RecordCodecBuilder.create(builder -> builder.group(
        Codec.string(1, 256).optionalFieldOf("name").forGetter(SpawnEggDefinition::name),
        Identifier.CODEC.optionalFieldOf("model").forGetter(SpawnEggDefinition::model)
    ).apply(builder, SpawnEggDefinition::new));

    public ItemStack create(Identifier id, String entityName) {
        var stack = new ItemStack(DatapackEntities.SPAWN_EGG.get());
        var tag = new CompoundTag();
        tag.putString("entity", id.toString());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.ITEM_NAME, name.map(Component::translatable).orElseGet(() ->
            Component.translatable("item.diversitycore.spawn_egg.format", Component.translatable(entityName))));
        model.ifPresent(value -> stack.set(DataComponents.ITEM_MODEL, value));
        return stack;
    }
}
