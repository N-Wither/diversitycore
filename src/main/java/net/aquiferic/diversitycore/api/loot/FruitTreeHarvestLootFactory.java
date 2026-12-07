package net.aquiferic.diversitycore.api.loot;

import net.minecraft.world.level.storage.loot.LootTable;

/** Supplies a fresh block-interaction loot table builder during data generation. */
@FunctionalInterface
public interface FruitTreeHarvestLootFactory {
    LootTable.Builder create(FruitTreeHarvestLootContext context);
}
