package net.aquiferic.diversitycore.client.screen;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Validate the actual pack resource during layout, not during frame extraction. */
record GuidebookImage(Identifier id, int width, int height, Component error) {
    static GuidebookImage load(Identifier id) {
        var resource = Minecraft.getInstance().getResourceManager().getResource(id);
        if (resource.isEmpty()) return failure(id, "missing_image");
        if (!id.getPath().endsWith(".png")) return failure(id, "unsupported_image");
        try (var input = resource.get().open(); var png = NativeImage.read(input)) {
            return new GuidebookImage(id, png.getWidth(), png.getHeight(), null);
        } catch (IOException | RuntimeException ex) {
            return failure(id, "invalid_image");
        }
    }

    private static GuidebookImage failure(Identifier id, String key) {
        return new GuidebookImage(id, 0, 0, Component.translatable("screen.diversitycore.guidebook." + key, id.toString()));
    }

    int measure(int available, int limit) {
        if (error != null) {
            var font = Minecraft.getInstance().font;
            return font.split(error, available - 8).size() * font.lineHeight + 10;
        }
        return Math.clamp(Math.round((float) available * height / width), 1, limit);
    }

    void draw(GuiGraphicsExtractor g, int x, int y, int available, int h, String align) {
        if (error != null) {
            g.fill(x, y, x + available, y + h, 0xffffe5de);
            g.textWithWordWrap(Minecraft.getInstance().font, error, x + 4, y + 5, available - 8, 0xff902c20, false);
            return;
        }
        int w = Math.clamp(Math.round((float) h * width / height), 1, available);
        int left = GuidebookElements.aligned(align, x, x + available, w);
        g.blit(id, left, y, left + w, y + h, 0, 1, 0, 1);
    }
}
