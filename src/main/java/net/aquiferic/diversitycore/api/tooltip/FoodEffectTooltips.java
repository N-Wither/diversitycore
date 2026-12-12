package net.aquiferic.diversitycore.api.tooltip;

import net.aquiferic.diversitycore.config.ClientConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

final class FoodEffectTooltips {
    private FoodEffectTooltips() {}

    static void append(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        var consumable = stack.get(DataComponents.CONSUMABLE);
        if (consumable == null || !ClientConfig.showFoodEffects()) {
            return;
        }

        var display = event.getDisplay();
        if (display.shows(DataComponents.CONSUMABLE)) {
            for (var effect : consumable.onConsumeEffects()) {
                if (effect instanceof ApplyStatusEffectsConsumeEffect application && application.probability() > 0) {
                    for (var instance : application.effects()) {
                        appendEffect(event, instance, application.probability() < 1);
                    }
                }
            }
        }

        var stewEffects = stack.get(DataComponents.SUSPICIOUS_STEW_EFFECTS);
        // Vanilla already shows stew effects in creative tooltips.
        if (stewEffects != null && !event.getFlags().isCreative() && display.shows(DataComponents.SUSPICIOUS_STEW_EFFECTS)) {
            for (var entry : stewEffects.effects()) {
                appendEffect(event, entry.createEffectInstance(), false);
            }
        }
    }

    private static void appendEffect(ItemTooltipEvent event, MobEffectInstance instance, boolean chance) {
        var effect = instance.getEffect();
        var line = PotionContents.getPotionDescription(effect, instance.getAmplifier());
        if (!effect.value().isInstantaneous()) {
            line = Component.translatable("potion.withDuration", line,
                    MobEffectUtil.formatDuration(instance, 1.0F, event.getContext().tickRate()));
        }
        if (chance) {
            line = Component.translatable("tooltip.diversitycore.food_effect.chance", line);
        }
        var color = switch (effect.value().getCategory()) {
            case BENEFICIAL -> ChatFormatting.GREEN;
            case HARMFUL -> ChatFormatting.RED;
            case NEUTRAL -> ChatFormatting.GRAY;
        };
        event.getToolTip().add(line.withStyle(color));
    }
}
