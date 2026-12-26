package net.aquiferic.diversitycore.api.recipe;

import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.aquiferic.diversitycore.api.registry.TagValidator;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.worldgen.BootstrapContextAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Declare recipes during mod construction. Bind for runtime defaults or freeze for datagen only. */
public final class RecipeRegistry {
    private final String namespace;
    private final Map<Identifier, RecipeDeclaration<?>> recipes = new LinkedHashMap<>();
    private final Map<Identifier, JsonObject> jsonRecipes = new LinkedHashMap<>();
    private final DeferredRegister<RecipeType<?>> types;
    private final DeferredRegister<RecipeSerializer<?>> serializers;
    private final Set<Identifier> typeIds = new LinkedHashSet<>();
    private final Set<Supplier<? extends RecipeType<?>>> syncedTypes = new LinkedHashSet<>();
    private boolean frozen;
    private boolean bound;

    public RecipeRegistry(String namespace) {
        this.namespace = TagValidator.parse(java.util.Objects.requireNonNull(namespace, "namespace") + ":validation").getNamespace();
        types = DeferredRegister.create(Registries.RECIPE_TYPE, this.namespace);
        serializers = DeferredRegister.create(Registries.RECIPE_SERIALIZER, this.namespace);
    }
    public String namespace() { return namespace; }
    public boolean isFrozen() { return frozen; }
    public int size() { return recipes.size() + jsonRecipes.size(); }
    /** Closing an already frozen registry is harmless. */
    public void freeze() { frozen = true; }

    /**
     * Declares a native recipe type and serializer under the same ID.
     * A type marked for sync must supply a serializer with a network codec.
     */
    public <T extends Recipe<?>> RecipeTypeEntry<T> registerType(String path,
            Supplier<RecipeSerializer<T>> serializer, boolean syncToClient) {
        Identifier id = id(path);
        java.util.Objects.requireNonNull(serializer, "serializer");
        if (!typeIds.add(id)) throw new IllegalArgumentException("Duplicate recipe type " + id);
        var type = types.register(path, () -> RecipeType.<T>simple(id));
        var serializerHolder = serializers.register(path, serializer);
        if (syncToClient) syncedTypes.add(type);
        return new RecipeTypeEntry<>(type, serializerHolder);
    }

    /** Registers a native recipe type with a factory that creates its specialized JSON builder. */
    public <T extends Recipe<?>, B extends RecipeJsonBuilder<B>> RecipeJsonTypeEntry<T, B> registerType(
            String path, Supplier<RecipeSerializer<T>> serializer, boolean syncToClient,
            Function<Identifier, B> builderFactory) {
        Objects.requireNonNull(builderFactory, "builderFactory");
        return new RecipeJsonTypeEntry<>(registerType(path, serializer, syncToClient), builderFactory);
    }

    /** Binds native registrations and closes declarations for this namespace. */
    public void register(IEventBus bus) {
        java.util.Objects.requireNonNull(bus, "bus");
        if (bound) throw new IllegalStateException("Recipe registry is already bound for " + namespace);
        bound = true;
        freeze();
        if (size() > 0) RuntimeRecipePack.bind(bus, this);
        if (!typeIds.isEmpty()) {
            types.register(bus);
            serializers.register(bus);
        }
        if (!syncedTypes.isEmpty()) NeoForge.EVENT_BUS.addListener(this::syncTypes);
    }

    private void syncTypes(OnDatapackSyncEvent event) {
        for (var type : syncedTypes) event.sendRecipes(type.get());
    }

    void ensureOpen() {
        if (frozen) throw new IllegalStateException("Recipe declarations are closed for " + namespace);
    }
    private Identifier id(String path) {
        ensureOpen();
        if (path == null || path.indexOf(':') >= 0) throw new IllegalArgumentException("Expected a recipe path without namespace: " + path);
        return TagValidator.parse(namespace + ":" + path);
    }
    void add(RecipeDeclaration<?> declaration) {
        ensureOpen();
        requireAvailable(declaration.id);
        recipes.put(declaration.id, declaration);
    }

    private void requireAvailable(Identifier id) {
        if (recipes.containsKey(id) || jsonRecipes.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate recipe ID: " + id);
        }
    }

    /** Registers a snapshot of the JSON at a path relative to this namespace's recipe directory. */
    public void json(String path, JsonObject recipe) {
        Identifier id = id(path);
        if (path.endsWith(".json")) throw new IllegalArgumentException("Expected a recipe path without .json: " + path);
        requireAvailable(id);
        jsonRecipes.put(id, Objects.requireNonNull(recipe, "recipe").deepCopy());
    }

    /** Returns detached recipe JSON for a frozen registry. */
    public Map<Identifier, JsonObject> jsonRecipes() {
        if (!frozen) throw new IllegalStateException("Freeze recipe declarations before datagen: " + namespace);
        Map<Identifier, JsonObject> snapshots = new LinkedHashMap<>();
        jsonRecipes.forEach((id, json) -> snapshots.put(id, json.deepCopy()));
        return Collections.unmodifiableMap(snapshots);
    }

    /**
     * Declares a custom recipe alongside vanilla recipes, using the same IDs and data provider.
     * The factory runs during datagen with access to registry lookups.
     */
    public <T extends Recipe<?>> CustomRecipeDeclaration<T> custom(String path, RecipeTypeEntry<T> type,
            Function<? super BootstrapContextAccess, ? extends T> factory) {
        return new CustomRecipeDeclaration<>(this, id(path), type, factory);
    }

    public <T extends Recipe<?>> CustomRecipeDeclaration<T> custom(String path, RecipeJsonTypeEntry<T, ?> type,
            Function<? super BootstrapContextAccess, ? extends T> factory) {
        return custom(path, type.nativeEntry(), factory);
    }

    public ShapedRecipe shaped(String path, ItemLike result) {
        return new ShapedRecipe(this, id(path), RecipeResult.of(result));
    }

    public ShapedRecipe shaped(String path, String result) {
        return new ShapedRecipe(this, id(path), RecipeResult.of(result));
    }

    public ShapelessRecipe shapeless(String path, ItemLike result) {
        return new ShapelessRecipe(this, id(path), RecipeResult.of(result));
    }

    public ShapelessRecipe shapeless(String path, String result) {
        return new ShapelessRecipe(this, id(path), RecipeResult.of(result));
    }

    public CookingRecipe smelting(String path, ItemLike result) {
        return new CookingRecipe(this, id(path), RecipeResult.of(result), CookingRecipe.Kind.SMELTING);
    }

    public CookingRecipe smelting(String path, String result) {
        return new CookingRecipe(this, id(path), RecipeResult.of(result), CookingRecipe.Kind.SMELTING);
    }

    public CookingRecipe blasting(String path, ItemLike result) {
        return new CookingRecipe(this, id(path), RecipeResult.of(result), CookingRecipe.Kind.BLASTING);
    }

    public CookingRecipe blasting(String path, String result) {
        return new CookingRecipe(this, id(path), RecipeResult.of(result), CookingRecipe.Kind.BLASTING);
    }

    public CookingRecipe smoking(String path, ItemLike result) {
        return new CookingRecipe(this, id(path), RecipeResult.of(result), CookingRecipe.Kind.SMOKING);
    }

    public CookingRecipe smoking(String path, String result) {
        return new CookingRecipe(this, id(path), RecipeResult.of(result), CookingRecipe.Kind.SMOKING);
    }

    public CookingRecipe campfireCooking(String path, ItemLike result) {
        return new CookingRecipe(this, id(path), RecipeResult.of(result), CookingRecipe.Kind.CAMPFIRE);
    }

    public CookingRecipe campfireCooking(String path, String result) {
        return new CookingRecipe(this, id(path), RecipeResult.of(result), CookingRecipe.Kind.CAMPFIRE);
    }

    public StonecuttingRecipe stonecutting(String path, ItemLike result) {
        return new StonecuttingRecipe(this, id(path), RecipeResult.of(result));
    }

    public StonecuttingRecipe stonecutting(String path, String result) {
        return new StonecuttingRecipe(this, id(path), RecipeResult.of(result));
    }

    public SmithingTransformRecipe smithingTransform(String path, ItemLike result) {
        return new SmithingTransformRecipe(this, id(path), RecipeResult.of(result));
    }

    public SmithingTransformRecipe smithingTransform(String path, String result) {
        return new SmithingTransformRecipe(this, id(path), RecipeResult.of(result));
    }

    public SmithingTrimRecipe smithingTrim(String path, ResourceKey<TrimPattern> pattern) {
        return new SmithingTrimRecipe(this, id(path), pattern);
    }

    /** Emits native recipes into a 26.3 bootstrap output. Safe to repeat for multiple datagen runs. */
    public void generate(RecipeOutput output) {
        if (!frozen) throw new IllegalStateException("Freeze recipe declarations before datagen: " + namespace);
        for (var declaration : recipes.values()) {
            try {
                declaration.build(output);
            } catch (RuntimeException error) {
                throw new IllegalStateException("Failed to generate recipe " + declaration.id + ": " + error.getMessage(), error);
            }
        }
    }
}
