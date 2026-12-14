package net.aquiferic.diversitycore.verification;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.aquiferic.diversitycore.client.screen.GuidebookScreen;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.aquiferic.diversitycore.content.item.GuidebookItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** 通过正常的物品使用和实体同步入口验证专用服重载与维度切换。 */
@EventBusSubscriber(modid = "diversitycore_verification", value = Dist.CLIENT)
public final class WorldLifecycleVerification {
    private static final String SIGNAL = System.getProperty("diversitycore.verifyLifecycleSignal", "");
    private static GuidebookScreen openedBook;
    private static UUID originalMob;
    private static int phase;
    private static int ticks;
    private static boolean denied;

    private WorldLifecycleVerification() {}

    @SubscribeEvent
    public static void chat(ClientChatReceivedEvent.System event) {
        if (!SIGNAL.isBlank() && phase == 3 && event.getMessage().getContents() instanceof TranslatableContents text
            && text.getKey().equals("message.diversitycore.guidebook_unavailable")) denied = true;
    }

    @SubscribeEvent
    public static void inspect(ClientTickEvent.Post event) throws IOException {
        if (SIGNAL.isBlank()) return;
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || client.level == null || client.gameMode == null) return;
        if (++ticks > 1800) throw new AssertionError("Lifecycle verification timed out in phase " + phase);
        if (ticks % 5 != 0) return;
        var nearby = client.level.getEntitiesOfClass(DatapackMob.class, player.getBoundingBox().inflate(16),
            mob -> mob.logicalId().filter(id -> id.getPath().equals("lifecycle_probe")).isPresent());
        switch (phase) {
            case 0 -> {
                if (!signal("initial") || nearby.isEmpty() || !(player.getMainHandItem().getItem() instanceof GuidebookItem)) return;
                originalMob = nearby.getFirst().getUUID();
                client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                phase = 1;
            }
            case 1 -> {
                if (!(client.gui.screen() instanceof GuidebookScreen book)) return;
                openedBook = book;
                marker("BOOK_OPEN");
                phase = 2;
            }
            case 2 -> {
                if (!signal("removed")) return;
                if (client.gui.screen() != openedBook) throw new AssertionError("Reload replaced the open snapshot");
                openedBook.onClose();
                phase = 3;
                client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            }
            case 3 -> {
                if (client.gui.screen() instanceof GuidebookScreen) throw new AssertionError("Removed book reopened");
                if (!denied) return;
                marker("BOOK_REMOVED");
                phase = 4;
            }
            case 4 -> {
                if (!signal("restored")) return;
                client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                phase = 5;
            }
            case 5 -> {
                if (!(client.gui.screen() instanceof GuidebookScreen book)) return;
                openedBook = book;
                client.getWindow().setWindowed(430, 320);
                phase = 6;
            }
            case 6 -> {
                if (client.getWindow().getWidth() > 500) return;
                int width = client.getWindow().getGuiScaledWidth();
                int height = client.getWindow().getGuiScaledHeight();
                if (openedBook.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                    .anyMatch(widget -> widget.getX() < 0 || widget.getY() < 0 || widget.getRight() > width || widget.getBottom() > height)) {
                    throw new AssertionError("Guidebook controls exceeded the resized viewport");
                }
                Screenshot.grab(client, false);
                openedBook.onClose();
                marker("BOOK_RESTORED_AND_RESIZED");
                phase = 7;
            }
            case 7 -> {
                if (client.level.dimension() != Level.NETHER || nearby.stream().noneMatch(mob -> !mob.getUUID().equals(originalMob))) return;
                if (nearby.stream().anyMatch(mob -> mob.getUUID().equals(originalMob))) {
                    throw new AssertionError("Overworld entity remained tracked in the Nether");
                }
                marker("NETHER_ENTITY");
                phase = 8;
            }
            case 8 -> {
                if (client.level.dimension() != Level.OVERWORLD || nearby.stream().noneMatch(mob -> mob.getUUID().equals(originalMob))) return;
                marker("OVERWORLD_ENTITY_RETRACKED");
                client.stop();
                phase = 9;
            }
            default -> {}
        }
    }

    private static boolean signal(String expected) throws IOException {
        var path = Path.of(SIGNAL);
        return Files.isRegularFile(path) && Files.readString(path).strip().equals(expected);
    }

    private static void marker(String value) {
        System.out.println("DCORE_LIFECYCLE_" + value);
    }
}
