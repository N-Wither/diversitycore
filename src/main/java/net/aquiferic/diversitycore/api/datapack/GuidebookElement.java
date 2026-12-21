package net.aquiferic.diversitycore.api.datapack;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.Identifier;

/** A block in a page's vertical flow. IDs are local to a page, classes are space-separated. */
public record GuidebookElement(String type, String id, String classes, String text,
                               Optional<Identifier> reference, Style style, Optional<GuidebookRecipe> display,
                               Optional<String> url, Optional<GuidebookStructure> structure) {
    public GuidebookElement(String type, String id, String classes, String text, Optional<Identifier> reference,
                            Style style, Optional<GuidebookRecipe> display, Optional<String> url) {
        this(type, id, classes, text, reference, style, display, url, Optional.empty());
    }
    public GuidebookElement(String type, String id, String classes, String text, Optional<Identifier> reference,
                            Style style, Optional<GuidebookRecipe> display) {
        this(type, id, classes, text, reference, style, display, Optional.empty());
    }
    public GuidebookElement(String type, String id, String classes, String text, Optional<Identifier> reference, Style style) {
        this(type, id, classes, text, reference, style, Optional.empty());
    }

    private static final String NAME = "[a-zA-Z_][a-zA-Z0-9_-]{0,63}";
    private static final Set<String> TYPES = Set.of("heading", "text", "note", "divider", "spacer", "item", "image", "recipe_view", "page_break", "link", "structure");
    private static final Codec<String> SELECTOR = Codec.string(1, 65).validate(s -> s.equals("*") || s.matches("[.#]?" + NAME)
        ? DataResult.success(s) : DataResult.error(() -> "Invalid guidebook selector " + s));
    static final Codec<Map<String, Style>> RULES = Codec.unboundedMap(SELECTOR, Style.CODEC)
        .validate(map -> map.size() <= 128 ? DataResult.success(map) : DataResult.error(() -> "Too many style rules"));
    public static final Codec<GuidebookElement> CODEC = RecordCodecBuilder.<GuidebookElement>create(b -> b.group(
        Codec.STRING.fieldOf("type").forGetter(GuidebookElement::type),
        Codec.string(0, 64).optionalFieldOf("id", "").forGetter(GuidebookElement::id),
        Codec.string(0, 256).optionalFieldOf("class", "").forGetter(GuidebookElement::classes),
        Codec.string(0, 4096).optionalFieldOf("text", "").forGetter(GuidebookElement::text),
        Identifier.CODEC.optionalFieldOf("reference").forGetter(GuidebookElement::reference),
        Style.CODEC.optionalFieldOf("style", Style.EMPTY).forGetter(GuidebookElement::style),
        GuidebookRecipe.CODEC.optionalFieldOf("display").forGetter(GuidebookElement::display),
        Codec.string(1, 1024).optionalFieldOf("url").forGetter(GuidebookElement::url),
        GuidebookStructure.CODEC.optionalFieldOf("structure").forGetter(GuidebookElement::structure)
    ).apply(b, GuidebookElement::new)).validate(element -> {
        if (element.type.equals("structure") != element.structure.isPresent()) {
            return DataResult.error(() -> "Only structure elements must have a structure definition");
        }
        if (element.type.equals("link") && element.reference.isPresent() == element.url.isPresent()) {
            return DataResult.error(() -> "Link requires exactly one entry reference or URL");
        }
        if (!TYPES.contains(element.type)) return DataResult.error(() -> "Unknown guidebook element " + element.type);
        if (!element.id.isEmpty() && !element.id.matches(NAME)) return DataResult.error(() -> "Invalid element ID");
        if (!element.classes.isBlank() && !element.classes.trim().matches(NAME + "(?: +" + NAME + ")*")) {
            return DataResult.error(() -> "Invalid element class list");
        }
        if ((element.type.equals("image") || element.type.equals("item") || element.type.equals("recipe_view")) && element.reference.isEmpty()) {
            return DataResult.error(() -> "Missing element reference");
        }
        return DataResult.success(element);
    });

    public Style resolve(Map<String, Style> rules) {
        var values = new HashMap<String, String>();
        values.putAll(rules.getOrDefault("*", Style.EMPTY).values);
        values.putAll(rules.getOrDefault(type, Style.EMPTY).values);
        for (var token : classes.split(" +")) {
            if (!token.isEmpty()) values.putAll(rules.getOrDefault("." + token, Style.EMPTY).values);
        }
        if (!id.isEmpty()) values.putAll(rules.getOrDefault("#" + id, Style.EMPTY).values);
        values.putAll(style.values);
        return new Style(values);
    }

    public record Style(Map<String, String> values) {
        public static final Style EMPTY = new Style(Map.of());
        private static final Codec<String> VALUE = Codec.either(Codec.string(1, 32), Codec.INT)
            .xmap(e -> e.map(s -> s, Object::toString), Either::left);
        public static final Codec<Style> CODEC = Codec.unboundedMap(Codec.string(1, 32), VALUE).comapFlatMap(values -> {
            for (var pair : values.entrySet()) {
                String v = pair.getValue();
                boolean valid = switch (pair.getKey()) {
                    case "color", "background-color", "border-color" -> v.matches("#[0-9a-fA-F]{6}");
                    case "text-align" -> Set.of("left", "center", "right").contains(v);
                    case "font-weight" -> v.equals("normal") || v.equals("bold");
                    case "font-style" -> v.equals("normal") || v.equals("italic");
                    case "width" -> v.matches("(?:100|[1-9][0-9]?)%") || v.matches("[1-9][0-9]{0,2}(?:px)?");
                    case "height", "line-height", "padding", "margin-top", "margin-bottom", "border-width" ->
                        v.matches("[0-9]{1,3}(?:px)?");
                    default -> false;
                };
                if (!valid) return DataResult.error(() -> "Invalid element property " + pair);
            }
            return DataResult.success(new Style(values));
        }, Style::values);

        public Style {
            values = Map.copyOf(values);
        }

        public int number(String name, int fallback) {
            String value = values.get(name);
            return value == null ? fallback : Integer.parseInt(value.replace("px", ""));
        }

        public int width(int available, int fallback) {
            var value = values.get("width");
            return value != null && value.endsWith("%")
                ? available * Integer.parseInt(value.substring(0, value.length() - 1)) / 100
                : number("width", fallback);
        }

        public int color(String name, int fallback) {
            String value = values.get(name);
            return value == null ? fallback : 0xff000000 | Integer.parseInt(value.substring(1), 16);
        }
    }
}
