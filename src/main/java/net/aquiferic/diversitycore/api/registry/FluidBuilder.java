package net.aquiferic.diversitycore.api.registry;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.FluidType;

public final class FluidBuilder extends ContentBuilder<FluidBuilder> {
    Identifier flowingTexture;
    Identifier bucketTexture;
    final Map<String, String> bucketNames = new LinkedHashMap<>();
    final Set<TagKey<Fluid>> tags = new LinkedHashSet<>();
    int tint = 0xFFFFFFFF;
    int tickRate = 5;
    int slopeFindDistance = 4;
    int levelDecreasePerBlock = 1;
    boolean hasBlock = true;
    boolean hasBucket = true;
    Supplier<? extends LiquidBlock> existingBlock;
    Supplier<? extends BucketItem> existingBucket;
    private final boolean thick;
    Consumer<FluidType.Properties> typeProperties = properties -> {};
    private Function<FluidType.Properties, FluidType> typeFactory = FluidType::new;

    FluidBuilder(ContentRegistry registry, Identifier id, boolean thick) {
        super(registry, id, "block/fluid");
        this.thick = thick;
        String preset = thick ? "thick" : "thin";
        texture = Identifier.fromNamespaceAndPath("diversitycore", "block/fluid/" + preset + "_fluid_still");
        flowingTexture = texture.withPath("block/fluid/" + preset + "_fluid_flow");
        if (thick) {
            tickRate = 30;
            slopeFindDistance = 2;
            levelDecreasePerBlock = 2;
        }
    }

    @Override
    protected FluidBuilder self() {
        return this;
    }

    public FluidBuilder stillTexture(String textureId) {
        return texture(textureId);
    }

    public FluidBuilder flowingTexture(String textureId) {
        return flowingTexture(Identifier.parse(textureId));
    }

    public FluidBuilder flowingTexture(Identifier textureId) {
        ensureMutable();
        flowingTexture = Objects.requireNonNull(textureId);
        return this;
    }

    /** Adds the source and flowing variants to a fluid tag. */
    public FluidBuilder tag(String id) {
        ensureMutable();
        tags.add(TagKey.create(Registries.FLUID, TagValidator.parse(id)));
        return this;
    }

    /** Adds the source and flowing variants to a fluid tag. */
    public FluidBuilder tag(TagKey<Fluid> tag) {
        ensureMutable();
        tags.add(TagValidator.validate(tag, Registries.FLUID));
        return this;
    }

    public FluidBuilder bucketTexture(String textureId) {
        ensureMutable();
        bucketTexture = Identifier.parse(textureId);
        return this;
    }

    public FluidBuilder bucketDisplayName(String locale, String name) {
        putDisplayName(bucketNames, locale, name);
        return this;
    }

    /** Accepts RGB; use {@link #tintArgb(int)} to specify alpha explicitly. */
    public FluidBuilder tint(int rgb) {
        return tintArgb(rgb | 0xFF000000);
    }

    public FluidBuilder tintArgb(int argb) {
        ensureMutable();
        tint = argb;
        return this;
    }

    public FluidBuilder noBlock() {
        ensureMutable();
        existingBlock = null;
        hasBlock = false;
        return this;
    }

    public FluidBuilder noBucket() {
        ensureMutable();
        existingBucket = null;
        hasBucket = false;
        return this;
    }

    /** Link a separately registered block without generating a block entry. */
    public FluidBuilder existingBlock(Supplier<? extends LiquidBlock> block) {
        noBlock();
        existingBlock = Objects.requireNonNull(block);
        return this;
    }

    /** Link a separately registered bucket without generating an item entry. */
    public FluidBuilder existingBucket(Supplier<? extends BucketItem> bucket) {
        noBucket();
        existingBucket = Objects.requireNonNull(bucket);
        return this;
    }

    public FluidBuilder tickRate(int ticks) {
        ensureMutable();
        if (ticks < 1) throw new IllegalArgumentException("Fluid tick rate must be positive");
        tickRate = ticks;
        return this;
    }

    public FluidBuilder slopeFindDistance(int distance) {
        ensureMutable();
        if (distance < 1) throw new IllegalArgumentException("Fluid slope distance must be positive");
        slopeFindDistance = distance;
        return this;
    }

    public FluidBuilder levelDecreasePerBlock(int decrease) {
        ensureMutable();
        if (decrease < 1 || decrease > 8) {
            throw new IllegalArgumentException("Fluid level decrease must be between 1 and 8");
        }
        levelDecreasePerBlock = decrease;
        return this;
    }

    public FluidBuilder type(Consumer<FluidType.Properties> configure) {
        ensureMutable();
        typeProperties = typeProperties.andThen(Objects.requireNonNull(configure));
        return this;
    }

    public FluidBuilder typeFactory(Function<FluidType.Properties, FluidType> factory) {
        ensureMutable();
        typeFactory = Objects.requireNonNull(factory);
        return this;
    }

    FluidType createType() {
        var properties = FluidType.Properties.create()
                .descriptionId("fluid." + id.getNamespace() + "." + id.getPath().replace('/', '.'))
                .canConvertToSource(false)
                .sound(SoundActions.BUCKET_FILL, thick ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL)
                .sound(SoundActions.BUCKET_EMPTY, thick ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY);
        if (thick) {
            properties.density(3000).viscosity(6000).canSwim(false).canDrown(false);
        }
        typeProperties.accept(properties);
        return typeFactory.apply(properties);
    }

    public FluidEntry register() {
        ensureMutable();
        var entry = registry.addFluid(this);
        markSubmitted();
        return entry;
    }
}
