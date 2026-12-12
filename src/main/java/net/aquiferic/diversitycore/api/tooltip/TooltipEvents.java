package net.aquiferic.diversitycore.api.tooltip;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/** Core's client event wiring for item tooltips. */
@ApiStatus.Internal
public final class TooltipEvents {
    private @Nullable AbstractContainerScreen<?> activeContainer;

    private TooltipEvents() {}

    public static void register(IEventBus gameBus) {
        var events = new TooltipEvents();
        gameBus.addListener(events::appendLines);
        gameBus.addListener(events::sampleKeys);
        gameBus.addListener(events::resetSession);
    }

    private void appendLines(ItemTooltipEvent event) {
        var player = event.getEntity();
        if (player == null || event.getItemStack().isEmpty() || event.getDisplay().hideTooltip()) {
            return;
        }
        var client = Minecraft.getInstance();
        if (!client.isSameThread() || player != client.player) {
            return;
        }
        var stack = event.getItemStack();
        FoodEffectTooltips.append(event);
        ItemTooltips.append(BuiltInRegistries.ITEM.getKey(stack.getItem()), stack, event.getDisplay(),
                client.isWindowActive() ? InputConstants::isKeyDown : key -> false, event.getToolTip());
    }

    private void sampleKeys(RenderFrameEvent.Pre event) {
        var client = Minecraft.getInstance();
        if (client.player == null || !client.isWindowActive() || client.gui.overlay() != null
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> container)) {
            if (activeContainer != null) {
                activeContainer = null;
                ItemTooltips.suspendToggles();
            }
            return;
        }
        if (activeContainer != container) {
            activeContainer = container;
            ItemTooltips.suspendToggles();
        }
        ItemTooltips.sampleToggles(InputConstants::isKeyDown);
    }

    private void resetSession(ClientPlayerNetworkEvent.LoggingOut event) {
        activeContainer = null;
        ItemTooltips.resetToggles();
    }
}
