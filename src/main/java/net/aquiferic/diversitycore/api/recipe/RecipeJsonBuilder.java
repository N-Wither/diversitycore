package net.aquiferic.diversitycore.api.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Objects;
import java.util.function.Consumer;
import net.aquiferic.diversitycore.api.registry.TagValidator;
import net.aquiferic.diversitycore.util.RecipeUtil.Json;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ConditionalOps;

/** Builds a recipe JSON object without looking up registry entries. */
public abstract class RecipeJsonBuilder<B extends RecipeJsonBuilder<B>> {
    private final Identifier serializerId;
    private final JsonObject json = new JsonObject();

    protected RecipeJsonBuilder(Identifier serializerId) {
        this.serializerId = Objects.requireNonNull(serializerId, "serializerId");
        json.addProperty("type", serializerId.toString());
    }

    /** Starts a generic builder for a fully qualified recipe serializer ID. */
    public static RecipeJsonBuilder<?> create(String serializerId) {
        return create(TagValidator.parse(serializerId));
    }

    static RecipeJsonBuilder<?> create(Identifier serializerId) {
        return new GenericBuilder(serializerId);
    }

    Identifier serializerId() {
        return serializerId;
    }

    protected abstract B self();

    public final B field(String name, JsonElement value) {
        Objects.requireNonNull(name, "field name");
        if (name.equals("type")) throw new IllegalArgumentException("The builder sets the recipe type");
        json.add(name, Objects.requireNonNull(value, "field value").deepCopy());
        return self();
    }

    /** Appends conditions that must all pass when the recipe is loaded. */
    public final B condition(Consumer<Json.Condition> configure) {
        var conditions = Json.condition(configure);
        if (conditions.isEmpty()) return self();
        var key = ConditionalOps.DEFAULT_CONDITIONS_KEY;
        var existing = json.get(key);
        if (existing == null) {
            json.add(key, conditions);
        } else {
            existing.getAsJsonArray().addAll(conditions);
        }
        return self();
    }

    /** Returns a snapshot that can be edited independently of the builder. */
    public final JsonObject build() {
        return json.deepCopy();
    }

    private static final class GenericBuilder extends RecipeJsonBuilder<GenericBuilder> {
        private GenericBuilder(Identifier serializerId) {
            super(serializerId);
        }

        @Override protected GenericBuilder self() { return this; }
    }
}
