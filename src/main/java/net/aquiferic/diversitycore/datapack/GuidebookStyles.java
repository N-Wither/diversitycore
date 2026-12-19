package net.aquiferic.diversitycore.datapack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.aquiferic.diversitycore.api.datapack.GuidebookStyle;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** Resolve author-facing style sheets once during reload, before filtering entries for each player. */
final class GuidebookStyles {
    private final ResourceManager resources;
    private final Map<Identifier, JsonObject> sheets = new HashMap<>();

    GuidebookStyles(ResourceManager resources) {
        this.resources = resources;
    }

    JsonObject cascade(JsonObject parent, JsonObject node) throws IOException {
        if (!node.has("stylesheet") && !node.has("style") && !node.has("theme")
            && !node.has("layout") && !node.has("accent") && !node.has("typography")) return parent;
        var result = parent.deepCopy();
        if (node.has("stylesheet")) {
            var id = Identifier.parse(node.get("stylesheet").getAsString());
            var sheet = sheets.get(id);
            if (sheet == null) {
                var path = id.withPath("diversitycore/book_styles/" + id.getPath() + ".json");
                sheet = DefinitionJson.read(resources.getResource(path)
                    .orElseThrow(() -> new IOException("Missing guidebook stylesheet " + id))).getAsJsonObject();
                sheets.put(id, sheet);
            }
            apply(result, sheet);
        }
        if (node.has("accent")) result.add("accent", node.get("accent"));
        for (String key : new String[]{"theme", "layout", "typography"}) {
            if (node.has(key)) merge(section(result, key), node.getAsJsonObject(key));
        }
        if (node.has("style")) apply(result, node.getAsJsonObject("style"));
        // Validate here even when this layer ends up with no children.
        GuidebookStyle.CODEC.parse(JsonOps.INSTANCE, result).getOrThrow();
        return result;
    }

    private static void merge(JsonObject target, JsonObject source) {
        source.entrySet().forEach(field -> {
            if (field.getKey().equals("rules")) {
                rules(target, field.getValue().getAsJsonObject());
            } else if (field.getKey().equals("regions")) {
                var regions = section(target, "regions");
                field.getValue().getAsJsonObject().entrySet().forEach(region -> regions.add(region.getKey(), region.getValue()));
            } else {
                target.add(field.getKey(), field.getValue());
            }
        });
    }

    private static void rules(JsonObject layout, JsonObject selectors) {
        var rules = section(layout, "rules");
        for (var selector : selectors.entrySet()) {
            var declarations = section(rules, selector.getKey());
            selector.getValue().getAsJsonObject().entrySet().forEach(p -> declarations.add(p.getKey(), p.getValue()));
        }
    }

    private static JsonObject section(JsonObject target, String key) {
        if (!target.has(key)) target.add(key, new JsonObject());
        return target.getAsJsonObject(key);
    }

    private static void apply(JsonObject target, JsonObject declarations) {
        for (var property : declarations.entrySet()) {
            var value = property.getValue();
            String name = property.getKey();
            switch (name) {
                case "background-color" -> section(target, "theme").add("paper_color", value);
                case "color" -> section(target, "theme").add("text_color", value);
                case "heading-color" -> section(target, "theme").add("heading_color", value);
                case "border-color" -> {
                    if (!value.getAsString().matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Invalid border-color");
                    target.addProperty("accent", Integer.parseInt(value.getAsString().substring(1), 16));
                }
                case "background-image", "border-image", "navigation-button", "navigation-hover", "navigation-disabled" -> {
                    String key = name.replace("-image", "").replace('-', '_');
                    var theme = section(target, "theme");
                    if ("none".equals(value.getAsString())) theme.remove(key);
                    else theme.add(key, value);
                }
                case "width", "height", "row-height", "row-gap" ->
                    section(target, "layout").addProperty(name.replace('-', '_'), pixels(value));
                case "rules" -> rules(section(target, "layout"), value.getAsJsonObject());
                case "regions" -> {
                    var regions = section(section(target, "layout"), "regions");
                    value.getAsJsonObject().entrySet().forEach(region -> {
                        var bounds = region.getValue();
                        if (bounds.isJsonPrimitive() && "auto".equals(bounds.getAsString())) regions.remove(region.getKey());
                        else regions.add(region.getKey(), bounds);
                    });
                }
                case "padding", "line-height" -> section(target, "typography").addProperty(name.replace('-', '_'), pixels(value));
                case "text-align" -> section(target, "typography").add("align", value);
                case "text-shadow" -> section(target, "typography").add("shadow", value);
                case "font-weight" -> section(target, "typography").addProperty("bold", enabled(value, "bold"));
                case "font-style" -> section(target, "typography").addProperty("italic", enabled(value, "italic"));
                default -> throw new IllegalArgumentException("Unknown guidebook property " + name);
            }
        }
    }

    private static int pixels(JsonElement value) {
        return Integer.parseInt(value.getAsString().replaceFirst("px$", ""));
    }

    private static boolean enabled(JsonElement value, String option) {
        if (value.getAsString().equals(option)) return true;
        if (value.getAsString().equals("normal")) return false;
        throw new IllegalArgumentException("Expected normal or " + option);
    }
}
