package net.aquiferic.diversitycore.api.loot;

import net.aquiferic.diversitycore.content.block.FruitLeavesBlock;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.Item;

public record FruitTreeHarvestLootContext(HolderLookup.Provider registries, FruitLeavesBlock leaves, Item fruit) {
}
