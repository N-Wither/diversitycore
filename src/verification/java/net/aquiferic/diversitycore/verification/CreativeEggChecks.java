package net.aquiferic.diversitycore.verification;

import java.util.HashSet;
import java.util.Locale;
import net.aquiferic.diversitycore.datapack.DatapackEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;

final class CreativeEggChecks {
    private CreativeEggChecks() {}

    private static boolean added;

    // 外部测试在两次 /reload 之间临时添加名为 ReloadProbe 的刷怪蛋。
    static boolean reloadComplete(Minecraft client, int ticks) {
        if (ticks > 1800) throw new AssertionError("Creative egg reload timed out");
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.getValue(Identifier.parse("minecraft:spawn_eggs"));
        long count = tab.getDisplayItems().stream().filter(stack -> stack.getHoverName().getString().equals("ReloadProbe")).count();
        var results = client.getConnection().searchTrees().creativeNameSearch().search("reloadprobe");
        if (ticks == 10) System.out.println("DCORE_EGG_RELOAD_READY");
        if (!added && count == 1 && results.size() == 1) {
            added = true;
            System.out.println("DCORE_EGG_ADDED");
        }
        if (added && count == 0 && results.isEmpty()) {
            System.out.println("DCORE_EGG_REMOVED");
            return true;
        }
        return false;
    }

    static void verify(Minecraft client) {
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.getValue(Identifier.parse("minecraft:spawn_eggs"));
        var ids = new HashSet<String>();
        for (var stack : tab.getDisplayItems()) {
            if (!stack.is(DatapackEntities.SPAWN_EGG.get())) continue;
            var id = stack.get(DataComponents.CUSTOM_DATA).copyTag().getString("entity").orElseThrow();
            if (!ids.add(id)) throw new AssertionError("Duplicate egg " + id);
            var name = stack.getHoverName().getString();
            var results = client.getConnection().searchTrees().creativeNameSearch().search(name.toLowerCase(Locale.ROOT));
            if (results.stream().noneMatch(found -> ItemStack.isSameItemSameComponents(found, stack))) {
                throw new AssertionError("Egg not searchable: " + name);
            }
            if (id.equals("diversitycore:thunder_ridge")) {
                var model = stack.get(DataComponents.ITEM_MODEL);
                var models = client.getModelManager();
                var resources = client.getResourceManager();
                var texture = Identifier.parse("diversitycore:textures/item/thunder_ridge_spawn_egg.png");
                var expected = resources.getResource(texture).isPresent()
                    ? "diversitycore:item/thunder_ridge_spawn_egg" : "minecraft:item/egg";
                var item = Identifier.parse("diversitycore:items/thunder_ridge_spawn_egg.json");
                try (var reader = resources.getResource(item).orElseThrow().openAsReader()) {
                    var definition = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                    var selected = definition.getAsJsonObject("model").get("model").getAsString();
                    if (!expected.equals(selected)) throw new AssertionError("Unexpected dragon egg model " + selected);
                    System.out.println("DCORE_DRAGON_EGG_MODEL " + selected);
                } catch (java.io.IOException failure) {
                    throw new AssertionError("Cannot read dragon egg item", failure);
                }
                if (!Identifier.parse("diversitycore:thunder_ridge_spawn_egg").equals(model)
                    || models.getItemModel(model) == models.getItemModel(Identifier.parse("diversitycore:missing_test_model"))) {
                    throw new AssertionError("Dragon egg model missing");
                }
            }
        }
        if (!ids.containsAll(java.util.Set.of("diversitycore:thunder_ridge", "diversitycore_example:jade_wisp",
            "diversitycore_example:forest_spirit", "diversitycore_example:lantern_ray"))) {
            throw new AssertionError("Missing creative spawn eggs: " + ids);
        }
        System.out.println("DCORE_CREATIVE_EGGS " + ids);
    }
}
