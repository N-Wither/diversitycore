package net.aquiferic.diversitycore.client;

import java.util.ArrayList;
import java.util.List;
import net.aquiferic.diversitycore.datapack.DatapackEntities;
import net.aquiferic.diversitycore.network.SpawnEggPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

final class CreativeSpawnEggs {
    private static final List<ItemStack> pending = new ArrayList<>();
    private static List<ItemStack> eggs = List.of();
    private static CreativeModeTab tab;
    private static CreativeModeTab.ItemDisplayParameters parameters;

    private CreativeSpawnEggs() {}

    static void build(BuildCreativeModeTabContentsEvent event) {
        if (!event.getTabKey().identifier().equals(Identifier.parse("minecraft:spawn_eggs"))) return;
        tab = event.getTab();
        parameters = event.getParameters();
        for (var egg : eggs) event.accept(egg.copy());
    }

    static void accept(SpawnEggPayload payload) {
        if (payload.first()) pending.clear();
        for (var stack : payload.eggs()) {
            if (stack.is(DatapackEntities.SPAWN_EGG.get()) && stack.getCount() == 1) pending.add(stack);
        }
        if (!payload.last()) return;
        eggs = List.copyOf(pending);
        pending.clear();
        // 同一连接执行 /reload 时，原版会复用创造栏和搜索索引。
        var connection = Minecraft.getInstance().getConnection();
        if (parameters == null || connection == null || parameters.holders() != connection.registryAccess()) return;
        tab.buildContents(parameters);
        var search = CreativeModeTabs.searchTab();
        search.buildContents(parameters);
        var items = List.copyOf(search.getDisplayItems());
        connection.searchTrees().updateCreativeTooltips(parameters.holders(), items);
        connection.searchTrees().updateCreativeTags(items);
    }

    static void clear() {
        eggs = List.of();
        pending.clear();
        tab = null;
        parameters = null;
    }
}
