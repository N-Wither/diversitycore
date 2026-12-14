package net.aquiferic.diversitycore.datapack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

final class GuidebookFiles {
    private static final int MAX_ASSEMBLED_CHARACTERS = 1024 * 1024;
    private final ResourceManager resources;
    private final Identifier book;
    private int characters;

    private GuidebookFiles(ResourceManager resources, Identifier book, JsonElement root) {
        this.resources = resources;
        this.book = book;
        characters = root.toString().length();
    }

    static JsonElement assemble(ResourceManager resources, Identifier id, JsonElement root) throws IOException {
        var files = new GuidebookFiles(resources, id, root);
        var data = root.getAsJsonObject();
        var chapters = files.expand(data, "chapters", "category_files", "book_categories", 32);
        for (var chapter : chapters) {
            files.expand(chapter.getAsJsonObject(), "entries", "entry_files", "book_entries", 64);
        }
        return data;
    }

    private JsonArray expand(JsonObject parent, String inline, String references, String directory, int limit) throws IOException {
        var contents = parent.has(inline) ? parent.getAsJsonArray(inline) : new JsonArray();
        if (contents.size() > limit) throw new IOException("Too many " + inline + " in " + book);
        var files = parent.remove(references);
        if (files == null) return contents;
        var paths = files.getAsJsonArray();
        if (paths.size() + contents.size() > limit) throw new IOException("Too many " + inline + " in " + book);
        for (var path : paths) {
            if (!path.isJsonPrimitive() || !path.getAsJsonPrimitive().isString()) {
                throw new IOException("Expected a relative resource path in " + references + " for " + book);
            }
            String relative = path.getAsString();
            if (relative.length() > 256 || !relative.matches("[a-z0-9_-]+(?:[./][a-z0-9_-]+)*")) {
                throw new IOException("Invalid resource path in " + references + ": " + relative);
            }
            var resource = book.withPath("diversitycore/" + directory + "/" + book.getPath() + "/" + relative + ".json");
            var source = resources.getResource(resource).orElseThrow(() -> new IOException("Missing guidebook resource " + resource));
            var fragment = DefinitionJson.read(source);
            characters += fragment.toString().length();
            if (characters > MAX_ASSEMBLED_CHARACTERS) throw new IOException("Assembled guidebook exceeds size limit: " + book);
            contents.add(fragment);
        }
        parent.add(inline, contents);
        return contents;
    }
}
