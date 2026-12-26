package net.aquiferic.diversitycore.api.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.aquiferic.diversitycore.datapack.GeneratedJsonPack;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.EmptyTagLookupWrapper;
import net.minecraft.data.recipes.RecipeBuilder;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.PackType;
import net.minecraft.util.PlaceholderLookupProvider;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.WithConditions;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.jspecify.annotations.Nullable;

/** Emit the same declarations as datagen before the server resolves tags and recipes. */
final class RuntimeRecipePack extends GeneratedJsonPack implements RecipeOutput {
    static void bind(IEventBus bus, RecipeRegistry registry) {
        bus.addListener((AddPackFindersEvent event) -> {
            if (event.getPackType() != PackType.SERVER_DATA) return;
            event.addRepositorySource(consumer -> {
                @SuppressWarnings("resource")
                var defaults = new RuntimeRecipePack(registry);
                consumer.accept(defaults.pack());
            });
        });
    }

    // Use registered items, but preserve symbolic tags and data-driven keys (e.g. trim patterns).
    private final HolderLookup.Provider builtins = EmptyTagLookupWrapper.wrap(
        RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    private final PlaceholderLookupProvider placeholders = new PlaceholderLookupProvider(builtins);

    private RuntimeRecipePack(RecipeRegistry registry) {
        super(PackType.SERVER_DATA, "diversitycore/recipes/" + registry.namespace(), registry.namespace() + " recipes");
        registry.generate(this);
        registry.jsonRecipes().forEach((id, json) -> put(id.withPrefix("recipe/"), json));
    }

    @SuppressWarnings("removal")
    @Override public Advancement.Builder advancement() {
        return Advancement.Builder.recipeAdvancement().parent(RecipeBuilder.ROOT_RECIPE_ADVANCEMENT);
    }

    @Override public <T> HolderGetter<T> lookup(ResourceKey<? extends Registry<? extends T>> key) {
        var existing = builtins.lookup(key);
        return existing.isPresent() ? existing.get() : placeholders.lookupOrThrow(key);
    }

    @Override @Deprecated
    public <T> Stream<Holder.Reference<T>> listContextElements(ResourceKey<? extends Registry<? extends T>> key) {
        return builtins.lookup(key).stream().flatMap(HolderLookup::listElements);
    }

    @Override public void accept(ResourceKey<Recipe<?>> key, Recipe<?> recipe, @Nullable AdvancementHolder advancement,
                                 ICondition... conditions) {
        encode(key.identifier().withPrefix("recipe/"), Recipe.DIRECT_CODEC, recipe, conditions);
        if (advancement != null)
            encode(advancement.id().withPrefix("advancement/"), Advancement.CODEC, advancement.value(), conditions);
    }

    private <T> void encode(Identifier path, Codec<T> codec, T value, ICondition[] conditions) {
        var ops = placeholders.createSerializationContext(JsonOps.INSTANCE);
        var encoded = conditions.length == 0 ? codec.encodeStart(ops, value)
            : ConditionalOps.createConditionalCodecWithConditions(codec).encodeStart(ops,
                Optional.of(new WithConditions<>(List.of(conditions), value)));
        put(path, encoded.getOrThrow());
    }
}
