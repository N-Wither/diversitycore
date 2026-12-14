package net.aquiferic.diversitycore.verification;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.aquiferic.diversitycore.client.renderer.DatapackMobRenderer;
import net.aquiferic.diversitycore.client.screen.GuidebookScreen;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.aquiferic.diversitycore.content.item.GuidebookItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

/** 只在独立联机验证配置中执行，按外部测试场景的节奏采样真机状态。 */
@EventBusSubscriber(modid = "diversitycore_verification", value = Dist.CLIENT)
public final class WorldQualificationVerification {
    private static final String SIGNAL = System.getProperty("diversitycore.verifyQualificationSignal", "");
    private static final long[] FRAMES = new long[240];
    private static int phase;
    private static int ticks;
    private static int frame;
    private static int models;
    private static int minModels;
    private static int maxModels;
    private static int warmup;
    private static long previousFrame;
    private static UUID navigator;
    private static double groundY;
    private static UUID wanderer;
    private static Vec3 wanderOrigin;

    private WorldQualificationVerification() {}

    @SubscribeEvent
    public static void countRenderedModels(RenderLivingEvent.Post<?, ?, ?> event) {
        if ((phase == 1 || phase == 3) && event.getRenderState() instanceof DatapackMobRenderer.State) models++;
    }

    @SubscribeEvent
    public static void rendered(RenderFrameEvent.Post event) {
        if (phase != 1 && phase != 3) return;
        long now = System.nanoTime();
        long interval = now - previousFrame;
        previousFrame = now;
        int renderedModels = models;
        models = 0;
        if (phase == 1 && renderedModels != 0 || phase == 3 && renderedModels < 40) {
            frame = 0;
            warmup = 0;
            return;
        }
        if (++warmup <= 100) return;
        if (frame == 0) {
            minModels = renderedModels;
            maxModels = renderedModels;
        }
        minModels = Math.min(minModels, renderedModels);
        maxModels = Math.max(maxModels, renderedModels);
        FRAMES[frame++] = interval;
        if (frame != FRAMES.length) return;
        Arrays.sort(FRAMES);
        String scene = phase == 1 ? "BASELINE" : "CROWD";
        System.out.printf(Locale.ROOT,
            "DCORE_FRAME_%s samples=%d visible=%d..%d p50=%.2fms p95=%.2fms p99=%.2fms%n",
            scene, FRAMES.length, minModels, maxModels, percentile(0.50), percentile(0.95), percentile(0.99));
        if (phase == 3) Screenshot.grab(Minecraft.getInstance(), false);
        phase++;
    }

    @SubscribeEvent
    public static void inspect(ClientTickEvent.Post event) throws IOException {
        if (SIGNAL.isBlank()) return;
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.gameMode == null) return;
        if (++ticks > 2200) throw new AssertionError("Qualification timed out in phase " + phase);
        if (ticks % 5 != 0) return;
        switch (phase) {
            case 0 -> {
                if (signal("book")) {
                    phase = 8;
                    return;
                }
                if (!signal("baseline") || client.gui.screen() != null) return;
                client.options.enableVsync().set(false);
                client.options.framerateLimit().set(260);
                startFrames(1);
            }
            case 2 -> {
                if (signal("crowd")) startFrames(3);
            }
            case 4 -> {
                if (!signal("ground")) return;
                var mobs = nearby(client, "navigation_probe");
                if (mobs.isEmpty() || !mobs.getFirst().onGround()) return;
                var mob = mobs.getFirst();
                if (mob.isNoGravity()) throw new AssertionError("Expected the ground definition before reload");
                navigator = mob.getUUID();
                groundY = mob.getY();
                System.out.println("DCORE_NAV_GROUND uuid=" + navigator + " y=" + groundY);
                phase = 5;
            }
            case 5 -> {
                if (!signal("flying")) return;
                var mob = navigationProbe(client);
                if (mob == null || !mob.isNoGravity() || mob.getY() < groundY + 1) return;
                System.out.println("DCORE_NAV_FLYING uuid=" + navigator + " y=" + mob.getY());
                Screenshot.grab(client, false);
                phase = 6;
            }
            case 6 -> {
                if (!signal("landed")) return;
                var mob = navigationProbe(client);
                if (mob == null || mob.isNoGravity() || !mob.onGround()) return;
                System.out.println("DCORE_NAV_LANDED uuid=" + navigator + " y=" + mob.getY());
                phase = 7;
            }
            case 7 -> {
                if (!signal("wander")) return;
                var mobs = nearby(client, "wander_probe");
                if (mobs.isEmpty()) return;
                var mob = mobs.getFirst();
                if (wanderer == null) {
                    wanderer = mob.getUUID();
                    wanderOrigin = new Vec3(mob.getX(), mob.getY(), mob.getZ());
                } else if (mob.getUUID().equals(wanderer)) {
                    double distance = wanderOrigin.subtract(mob.getX(), mob.getY(), mob.getZ()).horizontalDistance();
                    if (distance > 2) {
                        System.out.println("DCORE_WANDERED uuid=" + wanderer + " distance=" + distance);
                        phase = 8;
                    }
                }
            }
            case 8 -> {
                if (!signal("book") || !(client.player.getMainHandItem().getItem() instanceof GuidebookItem)) return;
                client.getWindow().setWindowed(320, 260);
                phase = 9;
            }
            case 9 -> {
                if (client.getWindow().getGuiScaledWidth() >= 332) return;
                if (!(client.gui.screen() instanceof GuidebookScreen book)) {
                    if (ticks % 20 == 0) client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
                    return;
                }
                press(book, "Ecology");
                press(book, "Welcome");
                Button link = button(book, "↗");
                Button next = button(book, "→");
                if (link.getBottom() > next.getY()) throw new AssertionError("Compact internal link shares the navigation row");
                Screenshot.grab(client, false);
                phase = 10;
            }
            case 10 -> {
                if (!(client.gui.screen() instanceof GuidebookScreen book)) return;
                press(book, "↗");
                if (!button(book, "→").active) throw new AssertionError("Compact internal link did not navigate to the entity entry");
                press(book, "→");
                System.out.println("DCORE_COMPACT_LINK_AND_IMAGE_PAGE");
                Screenshot.grab(client, false);
                phase = 11;
            }
            case 11 -> {
                client.stop();
                phase = 12;
            }
            default -> {}
        }
    }

    private static void startFrames(int nextPhase) {
        frame = 0;
        models = 0;
        warmup = 0;
        previousFrame = System.nanoTime();
        phase = nextPhase;
    }

    private static double percentile(double fraction) {
        return FRAMES[(int) Math.ceil(fraction * FRAMES.length) - 1] / 1_000_000.0;
    }

    private static List<DatapackMob> nearby(Minecraft client, String id) {
        return client.level.getEntitiesOfClass(DatapackMob.class, client.player.getBoundingBox().inflate(32),
            mob -> mob.logicalId().filter(key -> key.getNamespace().equals("dcore_motion") && key.getPath().equals(id)).isPresent());
    }

    private static DatapackMob navigationProbe(Minecraft client) {
        return nearby(client, "navigation_probe").stream().filter(mob -> mob.getUUID().equals(navigator)).findFirst().orElse(null);
    }

    private static boolean signal(String expected) throws IOException {
        var path = Path.of(SIGNAL);
        return Files.isRegularFile(path) && Files.readString(path).strip().equals(expected);
    }

    private static Button button(GuidebookScreen book, String name) {
        return book.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
            .filter(widget -> widget.getMessage().getString().equals(name)).findFirst().orElseThrow();
    }

    private static void press(GuidebookScreen book, String name) {
        var button = button(book, name);
        if (!button.active) throw new AssertionError("Inactive guidebook control: " + name);
        button.onPress(null);
    }
}
