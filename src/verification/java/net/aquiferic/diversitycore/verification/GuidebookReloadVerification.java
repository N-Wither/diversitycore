package net.aquiferic.diversitycore.verification;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.aquiferic.diversitycore.client.renderer.DatapackAnimations;
import net.aquiferic.diversitycore.client.renderer.DatapackModels;
import net.aquiferic.diversitycore.client.screen.GuidebookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.Identifier;

/** Test-only mutation of the disposable client resource pack between real reloads. */
final class GuidebookReloadVerification {
    private static final String NS = "diversitycore_example";
    private static final Identifier SPIRIT = Identifier.fromNamespaceAndPath(NS, "forest_spirit");
    private static final Identifier RAY = SPIRIT.withPath("lantern_ray");
    private static final String MODEL = "diversitycore/entity_models/forest_spirit.json";
    private static final String ANIMATIONS = "diversitycore/entity_animations/forest_spirit.json";
    private static final String TEXTURE = "textures/entity/forest_spirit.png";
    private final GuidebookScreen screen;
    private final Path pack;
    private final Map<Path, byte[]> originals = new LinkedHashMap<>();
    private final Map<String, byte[]> overrides = new LinkedHashMap<>();
    private final Object baseModel = DatapackModels.INSTANCE.find(SPIRIT);
    private final Object baseController = DatapackAnimations.INSTANCE.find(SPIRIT);
    private CompletableFuture<Void> operation;
    private int phase;
    private int readyTicks;
    private int releaseChecks;
    private boolean done;

    GuidebookReloadVerification(Minecraft client, GuidebookScreen screen, Path override) {
        this.screen = screen;
        pack = client.gameDirectory.toPath().resolve("resourcepacks/diversitycore-example");
        try {
            for (String path : new String[]{MODEL, ANIMATIONS, TEXTURE}) {
                originals.put(asset(path), Files.readAllBytes(asset(path)));
                overrides.put(path, Files.readAllBytes(override.resolve(path)));
            }
            originals.put(pack.resolve("pack.mcmeta"), Files.readAllBytes(pack.resolve("pack.mcmeta")));
        } catch (IOException failure) {
            throw new IllegalStateException("Could not read hot-reload fixture", failure);
        }
    }

    void tick(Minecraft client) {
        if (done || operation != null && !operation.isDone() || client.gui.overlay() != null || ++readyTicks < 16) return;
        readyTicks = 0;
        try {
            if (operation != null) operation.join();
            if (phase < 7 && client.gui.screen() != screen) throw new AssertionError("Guidebook closed during resource reload");
            switch (phase++) {
                case 0 -> {
                    for (var override : overrides.entrySet()) Files.write(asset(override.getKey()), override.getValue());
                    operation = client.reloadResourcePacks();
                }
                case 1 -> {
                    if (DatapackModels.INSTANCE.find(SPIRIT) == null || DatapackModels.INSTANCE.find(SPIRIT) == baseModel
                        || DatapackAnimations.INSTANCE.find(SPIRIT) == null || DatapackAnimations.INSTANCE.find(SPIRIT) == baseController) {
                        throw new AssertionError("Model or animation cache retained a stale generation");
                    }
                    try (var input = client.getResourceManager().getResource(SPIRIT.withPath(TEXTURE)).orElseThrow().open()) {
                        if (!java.util.Arrays.equals(input.readAllBytes(), overrides.get(TEXTURE))) {
                            throw new AssertionError("Resource manager did not apply the replacement texture");
                        }
                    }
                    System.out.println("DCORE_HOT_RELOAD_REPLACEMENT");
                    Screenshot.grab(client, false);
                }
                case 2 -> {
                    var metadata = com.google.gson.JsonParser.parseString(Files.readString(pack.resolve("pack.mcmeta"))).getAsJsonObject();
                    metadata.add("filter", com.google.gson.JsonParser.parseString("""
                        {"block":[{"namespace":"diversitycore_example","path":".*forest_spirit.*"}]}
                        """));
                    Files.writeString(pack.resolve("pack.mcmeta"), metadata.toString());
                    for (String path : overrides.keySet()) Files.delete(asset(path));
                    operation = client.reloadResourcePacks();
                }
                case 3 -> {
                    if (DatapackModels.INSTANCE.find(SPIRIT) != null || DatapackAnimations.INSTANCE.find(SPIRIT) != null
                        || client.getResourceManager().getResource(SPIRIT.withPath(TEXTURE)).isPresent()
                        || DatapackModels.INSTANCE.find(RAY) == null || DatapackAnimations.INSTANCE.find(RAY) == null) {
                        throw new AssertionError("Resource filters did not remove only the intended assets");
                    }
                    System.out.println("DCORE_HOT_RELOAD_MISSING");
                    if (ReleaseResourceVerification.ENABLED) {
                        screen.onClose();
                        phase = 8;
                    } else {
                        Screenshot.grab(client, false);
                    }
                }
                case 4 -> {
                    restore();
                    operation = client.reloadResourcePacks();
                }
                case 5 -> {
                    if (DatapackModels.INSTANCE.find(SPIRIT) == null || DatapackAnimations.INSTANCE.find(SPIRIT) == null
                        || client.getResourceManager().getResource(SPIRIT.withPath(TEXTURE)).isEmpty()) {
                        throw new AssertionError("Assets did not recover after the final reload");
                    }
                    System.out.println("DCORE_HOT_RELOAD_RESTORED");
                    Screenshot.grab(client, false);
                }
                case 6 -> {
                    screen.onClose();
                    System.out.println("DCORE_HOT_RELOAD_EXISTING_WORLD");
                    Screenshot.grab(client, false);
                }
                case 7 -> {
                    if (ReleaseResourceVerification.ENABLED && !ReleaseResourceVerification.soundsObserved()) {
                        if (++releaseChecks > 50) throw new AssertionError("Expected all three configured sound events");
                        phase = 7;
                        return;
                    }
                    done = true;
                    client.stop();
                }
                case 8 -> {
                    if (!ReleaseResourceVerification.crowdRendered()) {
                        if (++releaseChecks > 25) throw new AssertionError("World did not render at least 40 models during asset fallback");
                        phase = 8;
                        return;
                    }
                    System.out.println("DCORE_RELEASE_CROWD_WITH_MISSING_ASSETS");
                    Screenshot.grab(client, false);
                    client.gui.setScreen(screen);
                    releaseChecks = 0;
                    phase = 4;
                }
                default -> throw new IllegalStateException("Unexpected reload phase");
            }
        } catch (IOException | RuntimeException | AssertionError failure) {
            try {
                restore();
            } catch (IOException recovery) {
                failure.addSuppressed(recovery);
            }
            throw new IllegalStateException("Guidebook hot-reload verification failed", failure);
        }
    }


    private Path asset(String path) {
        return pack.resolve("assets").resolve(NS).resolve(path);
    }

    private void restore() throws IOException {
        for (var entry : originals.entrySet()) Files.write(entry.getKey(), entry.getValue());
    }
}
