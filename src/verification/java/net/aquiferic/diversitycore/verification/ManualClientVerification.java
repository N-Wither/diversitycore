package net.aquiferic.diversitycore.verification;

import net.aquiferic.diversitycore.client.screen.GuidebookScreen;
import net.aquiferic.diversitycore.datapack.Guidebooks;
import net.aquiferic.diversitycore.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Exercise the manual item, two sample extensions, a cross-style link and history in an isolated world. */
@EventBusSubscriber(modid = "diversitycore_verification", value = Dist.CLIENT)
public final class ManualClientVerification {
    private record Step(String name, int paper, String next) {}
    private static final Step[] STEPS = {
        new Step("home", 0xeffafa, "Wrench"),
        new Step("wrench", 0xeffafa, "reopen"),
        new Step("restored", 0xeffafa, "scroll"),
        new Step("wrench-recipe", 0xeffafa, "菜园笔记"),
        new Step("garden", 0xeef1dc, "兔肉煲"),
        new Step("soup", 0xfff0d7, "↗"),
        new Step("carrot", 0xeef1dc, "‹"),
        new Step("back", 0xfff0d7, "⌂"),
        new Step("return", 0xeffafa, "菜园笔记"),
        new Step("index", 0xeef1dc, "Displays"),
        new Step("stonecutting", 0xeef1dc, "→"),
        new Step("smithing", 0xeef1dc, "→"),
        new Step("unsupported", 0xeef1dc, "→"),
        new Step("images", 0xeef1dc, "")
    };
    private static boolean reopen;
    private static int phase;
    private static int ticks;
    private static volatile int color = -1;
    private static long deadline;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("diversitycore.verifyManual")) return;
        var client = Minecraft.getInstance();
        if (!client.isGameLoadFinished()) return;
        if (deadline == 0) {
            deadline = System.nanoTime() + java.time.Duration.ofSeconds(90).toNanos();
            String world = "manual-" + System.currentTimeMillis();
            var settings = new LevelSettings(world, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT,
                true, WorldDataConfiguration.DEFAULT);
            client.createWorldOpenFlows().createFreshLevel(world, settings, WorldOptions.testWorldWithRandomSeed(),
                WorldPresets::createTestWorldDimensions, new TitleScreen());
            return;
        }
        if (System.nanoTime() > deadline) throw new AssertionError("Manual verification timed out in phase " + phase);
        var server = client.getSingleplayerServer();
        if (server == null || client.player == null || client.gameMode == null) return;
        if (phase == 0) {
            if (client.gui.screen() != null) return;
            server.execute(() -> server.getPlayerList().getPlayers().getFirst()
                .setItemInHand(InteractionHand.MAIN_HAND, Guidebooks.createStack(Guidebooks.MANUAL)));
            phase++;
            return;
        }
        if (phase == 1) {
            if (!client.player.getMainHandItem().is(ModItems.MANUAL.get())) return;
            client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
            phase++;
            return;
        }
        if (reopen) {
            if (client.gui.screen() != null) return;
            client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
            reopen = false;
            return;
        }
        if (!(client.gui.screen() instanceof GuidebookScreen book) || phase >= STEPS.length + 2) return;
        var step = STEPS[phase - 2];
        if (++ticks == 10) {
            int width = client.getWindow().getGuiScaledWidth();
            int left = (width - Math.min(520, width - 12)) / 2;
            var search = book.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
            if (button(book, "‹").getX() <= search.getRight()) throw new AssertionError("Toolbar overlaps index");
            if (step.name.equals("restored")) {
                button(book, "★");
                String name = net.minecraft.network.chat.Component.translatable("screen.diversitycore.guidebook.favorites").getString();
                button(book, "★ " + name + " (1)").onPress(null);
            }
            if (step.name.equals("home")) {
                String wrench = net.minecraft.network.chat.Component.translatable("item.diversitycore.wrench").getString();
                search.setValue(wrench);
                button(book, wrench);
                search.setValue("");
                button(book, "☆").onPress(null);
                button(book, "★").onPress(null);
                button(book, "☆");
            }
            int scale = client.getWindow().getGuiScale();
            int y = client.getWindow().getGuiScaledHeight() / 2;
            Screenshot.grab(client.gameDirectory, "manual-" + step.name + ".png",
                client.gameRenderer.mainRenderTarget(), 1, message -> System.out.println(message.getString()));
            Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
                try (image) {
                    color = image.getPixel((width - left - 7) * scale, y * scale) & 0xffffff;
                }
            });
        }
        if (color < 0) return;
        if (color != step.paper) throw new AssertionError("Wrong paper on " + step.name + ": " + Integer.toHexString(color));
        color = -1;
        ticks = 0;
        phase++;
        if (step.next.equals("reopen")) {
            var last = client.player.getMainHandItem().get(Guidebooks.LAST_READ_ENTRY.get());
            if (!net.minecraft.resources.Identifier.parse("diversitycore:wrench").equals(last)) {
                throw new AssertionError("The held manual did not receive the last read component: " + last);
            }
            button(book, "☆").onPress(null);
            book.onClose();
            reopen = true;
        } else if (step.next.equals("scroll")) {
            if (button(book, "→").active || !book.mouseScrolled(book.width * 0.7, book.height / 2.0, 0, -20)) {
                throw new AssertionError("Reopened wrench entry should have one scrollable sheet");
            }
            button(book, "★").onPress(null);
            button(book, "☆");
            System.out.println("DCORE_FAVORITES_RESTORED_AND_REMOVED");
            System.out.println("DCORE_MANUAL_READING_RESTORED");
        } else if (step.next.isEmpty()) {
            System.out.println("DCORE_MANUAL_STYLES_VERIFIED");
            client.stop();
        } else {
            if (step.name.equals("home")) {
                String title = net.minecraft.network.chat.Component.translatable("manual.diversitycore.github").getString();
                button(book, "↗ " + title).onPress(null);
                if (!(client.gui.screen() instanceof net.minecraft.client.gui.screens.ConfirmLinkScreen)) {
                    throw new AssertionError("External link did not require confirmation");
                }
                client.gui.setScreen(book);
            }
            String next = step.next.equals("Wrench")
                ? "→ " + net.minecraft.network.chat.Component.translatable("item.diversitycore.wrench").getString() : step.next;
            if (!button(book, next).active) throw new AssertionError("Inactive control " + next);
            button(book, next).onPress(null);
        }
    }

    private static Button button(GuidebookScreen book, String name) {
        return book.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
            .filter(button -> button.getMessage().getString().equals(name)).findFirst().orElseThrow();
    }
}
