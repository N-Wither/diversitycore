package net.aquiferic.diversitycore.mixin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.Decoder;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.aquiferic.diversitycore.api.registry.TagValidator;
import net.aquiferic.diversitycore.config.CommonConfig;
import net.aquiferic.diversitycore.util.RecipeUtil.Json;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.resources.RegistryLoadTask$PendingRegistration")
abstract class RecipeOutputTagMixin {
    @ModifyExpressionValue(method = "loadFromResource", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/util/StrictJsonParser;parse(Ljava/io/Reader;)Lcom/google/gson/JsonElement;"))
    private static JsonElement diversitycore$resolveRecipeOutput(JsonElement json, Decoder<?> decoder,
            RegistryOps<JsonElement> ops, ResourceKey<?> key, Resource resource) {
        if (!key.isFor(Registries.RECIPE) || !(json instanceof JsonObject recipe)
                || !(recipe.get("result") instanceof JsonObject result) || !result.has(Json.OUTPUT_TAG_KEY)) {
            return json;
        }
        if (result.has("id")) {
            throw new JsonParseException("Recipe result must specify either id or " + Json.OUTPUT_TAG_KEY);
        }
        var tag = TagKey.create(Registries.ITEM, TagValidator.parse(GsonHelper.getAsString(result, Json.OUTPUT_TAG_KEY)));
        var context = ConditionalOps.retrieveContext().codec().parse(ops, ops.emptyMap()).getOrThrow();
        var priority = CommonConfig.recipeOutputModPriority();
        var preferred = context.getTag(tag).stream()
            .filter(holder -> holder.value() != Items.AIR)
            .map(Holder::unwrapKey)
            .flatMap(Optional::stream)
            .map(ResourceKey::identifier)
            .min(Comparator.comparingInt((Identifier id) -> diversitycore$priorityOf(priority, id))
                .thenComparing(Identifier::toString));
        if (preferred.isPresent()) {
            result.remove(Json.OUTPUT_TAG_KEY);
            result.addProperty("id", preferred.get().toString());
        } else {
            var conditions = recipe.getAsJsonArray(ConditionalOps.DEFAULT_CONDITIONS_KEY);
            if (conditions == null) {
                conditions = new JsonArray();
                recipe.add(ConditionalOps.DEFAULT_CONDITIONS_KEY, conditions);
            }
            var never = new JsonObject();
            never.addProperty("type", "neoforge:never");
            conditions.add(never);
        }
        return recipe;
    }

    @Unique
    private static int diversitycore$priorityOf(List<String> priority, Identifier id) {
        int index = priority.indexOf(id.getNamespace());
        return index < 0 ? priority.size() : index;
    }
}
