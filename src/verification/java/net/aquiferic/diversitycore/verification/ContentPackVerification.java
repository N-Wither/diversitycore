package net.aquiferic.diversitycore.verification;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class ContentPackVerification {
    private ContentPackVerification() {}

    private static void reject(GameTestHelper helper, String field) {
        var json = com.google.gson.JsonParser.parseString(
            "{\"schema\":1,\"name\":\"test\",\"texture\":\"minecraft:block/stone\"," + field + "}").getAsJsonObject();
        try {
            net.aquiferic.diversitycore.datapack.content.ContentPacks.validateDefinition(
                Identifier.parse("harbor:invalid"), true, json);
        } catch (IllegalArgumentException expected) {
            return;
        }
        helper.fail("Accepted invalid definition " + field);
    }

    @SuppressWarnings("deprecation")
    static void verify(GameTestHelper helper) {
        reject(helper, "\"light\":16");
        reject(helper, "\"light\":1.2");
        reject(helper, "\"boxes\":[[0,1,2,3,0,4]]");
        reject(helper, "\"collison\":false");
        reject(helper, "\"collision\":1");
        reject(helper, "\"model\":\"test:duplicate\"");
        reject(helper, "\"max_stack_size\":100");
        reject(helper, "\"item_model\":\"harbor:../bad\"");
        var level = helper.getLevel();
        var pearl = BuiltInRegistries.ITEM.getOptional(Identifier.parse("harbor:pearl")).orElseThrow().getDefaultInstance();
        helper.assertValueEqual(pearl.getHoverName().getString(), "潮汐珍珠", "Literal item name");
        helper.assertTrue(pearl.get(DataComponents.CUSTOM_DATA).copyTag().getString("harbor").orElseThrow().equals("tide"),
            "Native data components");
        var wand = BuiltInRegistries.ITEM.getOptional(Identifier.parse("harbor:wand")).orElseThrow().getDefaultInstance();
        helper.assertValueEqual(wand.getMaxDamage(), 256, "Durability");
        helper.assertValueEqual(wand.getMaxStackSize(), 1, "Damageable items cannot stack");
        helper.assertValueEqual(pearl.getMaxStackSize(), 16, "Stack limit");
        helper.assertTrue(pearl.hasFoil() && pearl.get(DataComponents.LORE).lines().size() == 1, "Glint and lore");
        helper.assertTrue(pearl.is(TagKey.create(Registries.ITEM, Identifier.parse("harbor:pearls"))), "Pack tag");
        var food = BuiltInRegistries.ITEM.getOptional(Identifier.parse("harbor:biscuit")).orElseThrow();
        helper.assertValueEqual(food.getDefaultInstance().get(DataComponents.FOOD).nutrition(), 5, "Food");
        var id = Identifier.parse("harbor:lamp");
        var lamp = BuiltInRegistries.BLOCK.getOptional(id).orElseThrow();
        helper.assertTrue(lamp.asItem() instanceof BlockItem && BuiltInRegistries.ITEM.getKey(lamp.asItem()).equals(id),
            "Block and BlockItem share their ID");
        helper.assertTrue(level.getServer().getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, id)).isPresent(),
            "Recipe in startup pack");
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, lamp.defaultBlockState());
        var state = level.getBlockState(pos);
        helper.assertValueEqual(state.getLightEmission(), 13, "Light");
        var drops = Block.getDrops(state, level, pos, null);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(lamp.asItem()), "Generated self drop");
        var seat = BuiltInRegistries.BLOCK.getOptional(Identifier.parse("harbor:seat")).orElseThrow().defaultBlockState();
        var east = seat.rotate(Rotation.CLOCKWISE_90);
        helper.assertValueEqual(east.getValue(BlockStateProperties.HORIZONTAL_FACING), Direction.EAST, "Rotation");
        helper.assertTrue(!seat.getShape(level, pos).toAabbs().equals(east.getShape(level, pos).toAabbs()),
            "Asymmetric shape follows block rotation");
        helper.succeed();
    }
}
