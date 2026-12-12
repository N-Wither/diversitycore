package net.aquiferic.diversitycore.registry;

import static net.aquiferic.diversitycore.registry.ModRegistries.CONTENT;

import net.aquiferic.diversitycore.api.registry.ItemModelType;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;

public final class ModItems {
    public static final DeferredItem<Item> WRENCH = CONTENT.items().create("wrench")
        .maxStackSize(1)
        .displayName("en_us", "Wrench")
        .texture("diversitycore:item/wrench")
        .model(ItemModelType.HANDHELD)
        .tag("c:wrenches")
        .register();

    public static final DeferredItem<Item> SALT = CONTENT.items().create("salt")
        .displayName("Salt")
        .tag("c:dusts/salt")
        .register();

    private ModItems() {
    }

    static void init() {
    }
}
