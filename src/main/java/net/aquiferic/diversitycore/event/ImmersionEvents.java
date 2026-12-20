package net.aquiferic.diversitycore.event;

import java.util.Collections;
import java.util.Comparator;
import java.util.Set;
import java.util.WeakHashMap;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.content.recipe.ImmersionRecipe;
import net.aquiferic.diversitycore.registry.ModRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = DiversityCore.MODID)
public final class ImmersionEvents {
    // One conversion per dip, even if a datapack defines a cycle.
    private static final Set<ItemEntity> CONVERTED = Collections.newSetFromMap(new WeakHashMap<>());

    private ImmersionEvents() {}

    @SubscribeEvent
    public static void afterTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity item) || !(item.level() instanceof ServerLevel level)
                || !item.isAlive()) return;
        var bounds = item.getBoundingBox().deflate(0.001);
        boolean wet = false;
        for (var pos : BlockPos.betweenClosed(bounds)) {
            var fluid = level.getFluidState(pos);
            if (fluid.isEmpty() || bounds.minY >= pos.getY() + fluid.getHeight(level, pos)) continue;
            wet = true;
            if (CONVERTED.contains(item)) return;
            var input = new ImmersionRecipe.Input(item.getItem(), fluid);
            var match = level.getServer().getRecipeManager().recipeMap()
                .getRecipesFor(ModRecipes.IMMERSION.type().get(), input, level)
                .min(Comparator.comparing(holder -> holder.id().identifier())).orElse(null);
            if (match == null) continue;
            var output = match.value().assemble(input);
            if (output.isEmpty()) return;
            int count = input.stack().getCount();
            int limit = output.getMaxStackSize();
            while (count > limit) {
                var extra = new ItemEntity(level, item.getX(), item.getY(), item.getZ(), output.copyWithCount(limit));
                extra.setDeltaMovement(item.getDeltaMovement());
                if (!level.addFreshEntity(extra)) return;
                CONVERTED.add(extra);
                count -= limit;
                item.setItem(input.stack().copyWithCount(count));
            }
            item.setItem(output.copyWithCount(count));
            CONVERTED.add(item);
            return;
        }
        if (!wet) CONVERTED.remove(item);
    }
}
