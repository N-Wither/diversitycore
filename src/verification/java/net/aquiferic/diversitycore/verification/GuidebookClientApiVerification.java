package net.aquiferic.diversitycore.verification;

import net.aquiferic.diversitycore.api.datapack.DatapackCatalog;
import net.aquiferic.diversitycore.client.screen.GuidebookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

/** 通过真实联机通道打开书并按下由第三方页型注册的按钮。 */
@EventBusSubscriber(modid = "diversitycore_verification", value = Dist.CLIENT)
public final class GuidebookClientApiVerification {
    private static final boolean ENABLED = Boolean.getBoolean("diversitycore.verifyBookApi");
    private static boolean registered;
    private static boolean rendered;
    private static boolean acknowledged;
    private static boolean rabbitRendered;
    private static int screenshotTick;
    private static int phase;
    private static int ticks;
    private record ThemeColors(int background, int border, int button) {}
    private static volatile ThemeColors capturedTheme;
    private static ThemeColors legacyTheme;

    private GuidebookClientApiVerification() {}

    @SubscribeEvent
    public static void message(ClientChatReceivedEvent.System event) {
        if (ENABLED && event.getMessage().getString().equals("DCORE_GUIDEBOOK_APPLIED_2")) acknowledged = true;
    }

    @SubscribeEvent
    public static void rendered(RenderLivingEvent.Post<?, ?, ?> event) {
        if (ENABLED && phase == 2 && event.getRenderState().entityType == net.minecraft.world.entity.EntityTypes.RABBIT) {
            rabbitRendered = true;
        }
    }

    @SubscribeEvent
    public static void inspect(ClientTickEvent.Post event) {
        if (!ENABLED) return;
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || client.gameMode == null) return;
        if (!registered) {
            GuidebookScreen.registerPageRenderer(GuidebookApiVerification.MACHINE, (quota, graphics, x, y, width, height) -> {
                if (quota != 2) throw new AssertionError("Unexpected typed page value: " + quota);
                graphics.text(client.font, Component.literal("Quota: " + quota), x, y, 0xFF000000, false);
                rendered = true;
            }, (quota, controls) -> controls.addButton(Component.literal("Apply"), 0, 20, 60, 20, GuidebookApiVerification.APPLY, quota));
            registered = true;
        }
        if (++ticks > 600) throw new AssertionError("Guidebook API verification timed out in phase " + phase);
        switch (phase) {
            case 0 -> {
                if (DatapackCatalog.bookId(player.getMainHandItem()).filter(GuidebookApiVerification.BOOK::equals).isEmpty()) return;
                client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                phase = 1;
            }
            case 1 -> {
                if (!(client.gui.screen() instanceof GuidebookScreen book)) {
                    if (ticks % 20 == 0) client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                    return;
                }
                button(book, "Introduction").onPress(null);
                button(book, "Rabbit").onPress(null);
                phase = 2;
            }
            case 2 -> {
                if (!rabbitRendered || !(client.gui.screen() instanceof GuidebookScreen book)) return;
                Screenshot.grab(client, false);
                captureTheme(client, book);
                screenshotTick = ticks;
                System.out.println("DCORE_GUIDEBOOK_VANILLA_PREVIEW");
                phase = 3;
            }
            case 3 -> {
                if (ticks - screenshotTick < 6 || capturedTheme == null || !(client.gui.screen() instanceof GuidebookScreen book)) return;
                if (!capturedTheme.equals(new ThemeColors(0xFF0000, 0x00FF00, 0x0000FF))) {
                    throw new AssertionError("Expected all three theme textures in the rendered frame: " + capturedTheme);
                }
                System.out.println("DCORE_GUIDEBOOK_FULL_THEME");
                button(book, "⌂").onPress(null);
                button(book, "Workshop").onPress(null);
                button(book, "Control").onPress(null);
                phase = 4;
            }
            case 4 -> {
                if (!rendered || !(client.gui.screen() instanceof GuidebookScreen book)) return;
                var apply = button(book, "Apply");
                if (!apply.active) throw new AssertionError("Server did not grant an interactive session");
                apply.onPress(null);
                phase = 5;
            }
            case 5 -> {
                if (!acknowledged) return;
                System.out.println("DCORE_GUIDEBOOK_TYPED_ACTION_ROUND_TRIP");
                openThemeFixture("");
                screenshotTick = ticks;
                phase = 6;
            }
            case 6 -> {
                if (ticks - screenshotTick < 6 || !(client.gui.screen() instanceof GuidebookScreen book)) return;
                captureTheme(client, book);
                phase = 7;
            }
            case 7 -> {
                if (capturedTheme == null) return;
                legacyTheme = capturedTheme;
                if (legacyTheme.background() != 0xF3E6C6 || legacyTheme.border() != 0x41664E) {
                    throw new AssertionError("Legacy handbooks should retain the default palette: " + legacyTheme);
                }
                openThemeFixture("""
                    ,"theme":{
                        "background":"diversitycore_verification:textures/gui/theme/background.png",
                        "border":"diversitycore_verification:textures/gui/theme/missing_border.png",
                        "navigation_button":"diversitycore_verification:textures/gui/theme/missing_button.png"
                    }
                    """);
                screenshotTick = ticks;
                phase = 8;
            }
            case 8 -> {
                if (ticks - screenshotTick < 6 || !(client.gui.screen() instanceof GuidebookScreen book)) return;
                captureTheme(client, book);
                phase = 9;
            }
            case 9 -> {
                if (capturedTheme == null) return;
                if (!capturedTheme.equals(new ThemeColors(0xFF0000, legacyTheme.border(), legacyTheme.button()))) {
                    throw new AssertionError("Missing theme textures should fall back independently: " + capturedTheme);
                }
                System.out.println("DCORE_GUIDEBOOK_LEGACY_AND_MISSING_THEME_FALLBACK");
                phase = 10;
                client.stop();
            }
            default -> {}
        }
    }

    private static void openThemeFixture(String fields) {
        GuidebookScreen.open(new net.aquiferic.diversitycore.network.GuidebookOpenPayload(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("diversitycore_verification", "theme_probe"),
            """
            {"schema":1,"title":"Theme probe","icon":"minecraft:book","cover":"minecraft:textures/item/book.png"
            """ + fields + "}"));
    }

    private static void captureTheme(Minecraft client, GuidebookScreen book) {
        capturedTheme = null;
        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();
        int left = (width - Math.min(380, width - 12)) / 2;
        int top = (height - Math.min(248, height - 12)) / 2;
        var close = button(book, "×");
        int buttonX = close.getX() + 4;
        int buttonY = close.getY() + 4;
        Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                int scale = client.getWindow().getGuiScale();
                capturedTheme = new ThemeColors(image.getPixel((left + 8) * scale, (top + 90) * scale) & 0xFFFFFF,
                    image.getPixel((left + 1) * scale, (top + 90) * scale) & 0xFFFFFF,
                    image.getPixel(buttonX * scale, buttonY * scale) & 0xFFFFFF);
            }
        });
    }

    private static Button button(GuidebookScreen book, String label) {
        return book.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
            .filter(button -> button.getMessage().getString().equals(label)).findFirst().orElseThrow();
    }
}
