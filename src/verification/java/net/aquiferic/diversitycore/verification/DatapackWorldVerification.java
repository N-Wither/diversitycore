package net.aquiferic.diversitycore.verification;

import net.aquiferic.diversitycore.client.screen.GuidebookScreen;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.aquiferic.diversitycore.content.item.GuidebookItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "diversitycore_verification", value = Dist.CLIENT)
public final class DatapackWorldVerification {
    private static int entityTicks;
    private static int creativeTicks;
    private static int bookTicks;
    private static GuidebookReloadVerification reload;
    private static final WorldCombatVerification COMBAT = new WorldCombatVerification();

    @SubscribeEvent
    public static void inspect(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("diversitycore.verifyDatapackWorld")) return;
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || client.level == null || client.gameMode == null) return;
        if (Boolean.getBoolean("diversitycore.verifyEntityVisuals")) {
            var id = net.minecraft.resources.Identifier.parse("diversitycore_example:jade_wisp");
            var model = net.aquiferic.diversitycore.client.renderer.DatapackModels.INSTANCE.find(id);
            var animations = net.aquiferic.diversitycore.client.renderer.DatapackAnimations.INSTANCE.find(id);
            if (model != null && model.root().hasChild("orb") && animations != null && animations.clips().containsKey("glide")
                && animations.layers().size() == 1 && animations.transitionTicks() == 5) {
                if (creativeTicks++ == 0) {
                    client.gui.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(
                        player, client.level.enabledFeatures(), false));
                    return;
                }
                if (creativeTicks < 10) return;
                if (Boolean.getBoolean("diversitycore.verifyEggReload")
                    && !CreativeEggChecks.reloadComplete(client, creativeTicks)) return;
                CreativeEggChecks.verify(client);
                VisualChecks.verify(model, animations);
                var dragon = net.minecraft.resources.Identifier.parse("diversitycore:thunder_ridge");
                var mesh = net.aquiferic.diversitycore.client.renderer.DatapackModels.INSTANCE.find(dragon);
                var controller = net.aquiferic.diversitycore.client.renderer.DatapackAnimations.INSTANCE.find(dragon);
                if (mesh == null || !mesh.root().getChild("root").getChild("body").hasChild("head")
                    || controller == null || !controller.clips().keySet().containsAll(java.util.Set.of("walk", "idle", "sway"))
                    || controller.layers().isEmpty()) {
                    throw new AssertionError("Missing built-in dragon visuals");
                }
                var probe = new net.aquiferic.diversitycore.client.renderer.DatapackMobRenderer.State();
                probe.entityType = net.aquiferic.diversitycore.datapack.DatapackEntities.CARRIER.get();
                if (!(client.getEntityRenderDispatcher().getRenderer(probe) instanceof
                    net.aquiferic.diversitycore.client.renderer.DatapackMobRenderer renderer)) {
                    throw new AssertionError("Missing dragon renderer");
                }
                var skin = dragon.withPath("textures/entity/thunder_ridge.png");
                var resources = client.getResourceManager();
                var expected = resources.getResource(skin).isPresent() ? skin
                    : net.minecraft.resources.Identifier.parse("minecraft:textures/block/dark_prismarine.png");
                var preview = new net.aquiferic.diversitycore.api.datapack.GuidebookChapter.EntityPreview(
                    dragon, skin, dragon, 2.8F);
                if (!renderer.getTextureLocation(renderer.preview(preview, 0)).equals(expected)
                    || resources.getResource(expected).isEmpty()) {
                    throw new AssertionError("Dragon texture selection failed: " + expected);
                }
                System.out.println("DCORE_THUNDER_RIDGE_RECEIVED " + expected);
                System.out.println("DCORE_SERVER_VISUALS_RECEIVED");
                client.stop();
            } else if (++entityTicks > 200) {
                throw new AssertionError("Missing server-defined skeleton or motion controller");
            }
            return;
        }
        if (Boolean.getBoolean("diversitycore.verifyMotion") || Boolean.getBoolean("diversitycore.verifyBookApi")
            || !System.getProperty("diversitycore.verifyLifecycleSignal", "").isBlank()
            || !System.getProperty("diversitycore.verifyQualificationSignal", "").isBlank()) return;
        if (Boolean.getBoolean("diversitycore.verifyCombat")) {
            COMBAT.tick(client, player);
            return;
        }
        if (reload != null) {
            reload.tick(client);
            return;
        }
        if (ReleaseResourceVerification.ENABLED && entityTicks == 0 && !ReleaseResourceVerification.crowdRendered()) return;
        if (entityTicks == 0 && Boolean.getBoolean("diversitycore.verifyPeerPresent")) {
            var connection = client.getConnection();
            if (connection == null || connection.getOnlinePlayers().size() < 2) return;
            System.out.println("DCORE_WORLD_TWO_CLIENTS " + player.getGameProfile().name());
        }

        if (entityTicks < 20) {
            var mobs = client.level.getEntitiesOfClass(DatapackMob.class, player.getBoundingBox().inflate(16),
                mob -> mob.logicalId().filter(id -> id.toString().equals("diversitycore_example:forest_spirit")).isPresent()
                    && mob.modelId() != null && mob.textureId() != null && mob.animationId() != null);
            var rays = client.level.getEntitiesOfClass(DatapackMob.class, player.getBoundingBox().inflate(16),
                mob -> mob.logicalId().filter(id -> id.toString().equals("diversitycore_example:lantern_ray")).isPresent()
                    && mob.modelId() != null && mob.modelId().getPath().equals("lantern_ray")
                    && mob.textureId() != null && mob.animationId() != null && mob.isNoGravity());
            if (mobs.isEmpty() || rays.isEmpty() || ++entityTicks != 20) return;
            System.out.println("DCORE_WORLD_ENTITY_SYNC forest_spirit=" + mobs.size() + " lantern_ray=" + rays.size());
            Screenshot.grab(client, false);
            return;
        }

        if (bookTicks == 0 && player.getMainHandItem().getItem() instanceof GuidebookItem) {
            bookTicks = 1;
            client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            return;
        }
        if (bookTicks > 0 && client.gui.screen() instanceof GuidebookScreen book) {
            switch (++bookTicks) {
                case 12 -> {
                    System.out.println("DCORE_WORLD_GUIDEBOOK_NETWORK");
                    if (java.nio.file.Files.isRegularFile(client.gameDirectory.toPath()
                        .resolve("diversitycore-guidebook-bookmarks.properties"))) {
                        press(book, "★");
                        if (!hasUsableButton(book, "→")) throw new AssertionError("Persisted bookmark did not restore the entity entry");
                        press(book, "⌂");
                        System.out.println("DCORE_WORLD_BOOKMARK_RESTORED");
                    }
                    search(book).setValue("Forest Spirit");
                    if (!hasButton(book, "Forest Spirit") || hasButton(book, "Welcome")) {
                        throw new AssertionError("Search did not filter visible entries");
                    }
                    search(book).setValue("");
                    System.out.println("DCORE_WORLD_GUIDEBOOK_SEARCH");
                    press(book, "Ecology");
                    boolean unlocked = Boolean.getBoolean("diversitycore.verifyUnlocked");
                    if (hasButton(book, "Glow berries") != unlocked) {
                        throw new AssertionError("Unexpected access to the glow berries entry");
                    }
                    System.out.println("DCORE_WORLD_PROGRESSION " + player.getGameProfile().name() + " unlocked=" + unlocked);
                    press(book, "Welcome");
                }
                case 19 -> {
                    if (hasUsableButton(book, "→")) {
                        press(book, "→");
                        press(book, "Browse contents");
                        if (!hasButton(book, "Ecology")) throw new AssertionError("Contents did not return to the chapter index");
                        System.out.println("DCORE_WORLD_GUIDEBOOK_CONTENTS");
                        press(book, "Ecology");
                        press(book, "Welcome");
                    }
                    press(book, "↗");
                    press(book, "‹");
                    if (!hasUsableButton(book, "↗")) throw new AssertionError("Back did not restore the source page");
                    press(book, "›");
                    if (!hasUsableButton(book, "→") || hasUsableButton(book, "↗")) {
                        throw new AssertionError("Forward did not restore the linked entity page");
                    }
                    System.out.println("DCORE_WORLD_GUIDEBOOK_HISTORY");
                }
                case 45 -> {
                    System.out.println("DCORE_WORLD_GUIDEBOOK_ENTITY_PREVIEW");
                    Screenshot.grab(client, false);
                }
                case 50 -> {
                    press(book, "→");
                }
                case 65 -> {
                    System.out.println("DCORE_WORLD_GUIDEBOOK_LINK_AND_PAGE");
                    Screenshot.grab(client, false);
                    press(book, "★");
                    if (hasUsableButton(book, "→")) press(book, "→");
                }
                case 70 -> {
                    System.out.println("DCORE_WORLD_GUIDEBOOK_GALLERY_FRAME");
                    Screenshot.grab(client, false);
                }
                case 72 -> {
                    press(book, "⌂");
                    press(book, "Ecology");
                    press(book, "Lantern Ray");
                }
                case 90 -> {
                    System.out.println("DCORE_WORLD_GUIDEBOOK_SECOND_ENTITY_PREVIEW");
                    Screenshot.grab(client, false);
                }
                case 100 -> {
                    if (Boolean.getBoolean("diversitycore.verifyEditedBook")) {
                        press(book, "⌂");
                        press(book, "Workshop");
                        press(book, "Reload Marker");
                        press(book, "↗ URL");
                        if (!(client.gui.screen() instanceof net.minecraft.client.gui.screens.ConfirmLinkScreen)) {
                            throw new AssertionError("An external guidebook link did not ask for confirmation");
                        }
                        client.gui.setScreen(book);
                        System.out.println("DCORE_WORLD_EDITED_BOOK_AND_LINK_CONFIRMATION " + player.getGameProfile().name());
                    }
                }
                case 108 -> {
                    String override = System.getProperty("diversitycore.verifyReloadAssets", "");
                    if (override.isBlank()) {
                        client.stop();
                    } else {
                        press(book, "⌂");
                        press(book, "Ecology");
                        press(book, "Forest Spirit");
                        reload = new GuidebookReloadVerification(client, book, java.nio.file.Path.of(override));
                    }
                }
                default -> {}
            }
        }
    }

    private static EditBox search(GuidebookScreen book) {
        return book.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
    }

    private static boolean hasUsableButton(GuidebookScreen book, String name) {
        return book.children().stream().anyMatch(child -> child instanceof Button button && button.active
            && button.getMessage().getString().equals(name));
    }

    private static boolean hasButton(GuidebookScreen book, String name) {
        return book.children().stream().anyMatch(child -> child instanceof Button button
            && button.getMessage().getString().equals(name));
    }

    private static void press(GuidebookScreen book, String name) {
        var button = book.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
            .filter(widget -> widget.active && widget.getMessage().getString().equals(name)).findFirst().orElseThrow();
        button.onPress(null);
    }
}
