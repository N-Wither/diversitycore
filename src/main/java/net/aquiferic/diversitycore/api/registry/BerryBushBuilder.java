package net.aquiferic.diversitycore.api.registry;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.aquiferic.diversitycore.content.item.CropSeedItem;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/** Registers a vanilla-style bush and the berry item used to plant it. */
public final class BerryBushBuilder extends ContentBuilder<BerryBushBuilder> {
    final ItemBuilder<Item> berryBuilder;
    Supplier<? extends Item> produce;
    boolean hurtsEntity = true;
    BerryBushEntry entry;

    BerryBushBuilder(ContentRegistry registry, Identifier id, Identifier berryId) {
        super(registry, id, "block");
        berryBuilder = new ItemBuilder<>(registry, berryId,
                properties -> new CropSeedItem(entry.block().get(), properties.useItemDescriptionPrefix()), true);
    }

    @Override
    protected BerryBushBuilder self() {
        return this;
    }

    /** Configures the plantable berry, including food properties, item name and tags. */
    public BerryBushBuilder berry(Consumer<ItemBuilder<Item>> configure) {
        ensureMutable();
        Objects.requireNonNull(configure).accept(berryBuilder);
        return this;
    }

    /**
     * Uses a separate produce item for the normal berry yield.
     * Harvesting or breaking a fruiting bush also drops one of its plantable items.
     */
    public BerryBushBuilder produce(Supplier<? extends Item> item) {
        ensureMutable();
        produce = Objects.requireNonNull(item);
        return this;
    }

    /** Defaults to vanilla damage rules. Setting false disables bush damage and preserves slowdown. */
    public BerryBushBuilder hurtsEntity(boolean value) {
        ensureMutable();
        hurtsEntity = value;
        return this;
    }

    public BerryBushEntry register() {
        ensureMutable();
        var result = registry.addBerryBush(this);
        berryBuilder.markSubmitted();
        markSubmitted();
        return result;
    }
}
