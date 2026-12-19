package net.aquiferic.diversitycore.datapack;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.datapack.GuidebookChapter;
import net.aquiferic.diversitycore.api.datapack.GuidebookDefinition;
import net.aquiferic.diversitycore.api.datapack.GuidebookStyle;
import net.aquiferic.diversitycore.network.GuidebookOpenPayload;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** Merge each independent resource atomically. The base book always wins ID collisions. */
final class GuidebookExtensions {
    private static final FileToIdConverter FILES = FileToIdConverter.json("diversitycore/book_extensions");
    private record Extension(Identifier id, Identifier book, int priority, JsonObject json) {
        boolean appendsEntries() { return json.has("category"); }
    }

    private GuidebookExtensions() {}

    static void apply(ResourceManager manager, Map<Identifier, GuidebookDefinition> books) {
        var extensions = new ArrayList<Extension>();
        FILES.listMatchingResources(manager).forEach((path, resource) -> {
            try {
                var json = DefinitionJson.read(resource).getAsJsonObject();
                var book = Identifier.parse(json.get("book").getAsString());
                if (!books.containsKey(book)) return;
                if (!"1".equals(json.get("schema").toString())) throw new IllegalArgumentException("Expected schema 1");
                int priority = json.has("priority") ? Integer.parseInt(json.get("priority").toString()) : 0;
                extensions.add(new Extension(FILES.fileToId(path), book, priority, json));
            } catch (IOException | RuntimeException error) {
                DiversityCore.LOGGER.warn("Skipping guidebook extension {} in {}: {}", path, resource.sourcePackId(), error.toString());
            }
        });
        // Collect all categories before targeting them, even if the target has a higher priority number.
        extensions.sort(Comparator.comparing(Extension::appendsEntries).thenComparingInt(Extension::priority)
            .thenComparing(extension -> extension.id().toString()));
        for (var extension : extensions) {
            try {
                var result = merge(manager, books.get(extension.book), extension);
                books.put(extension.book, result);
            } catch (IOException | RuntimeException error) {
                DiversityCore.LOGGER.warn("Skipping guidebook extension {} for {}: {}", extension.id, extension.book, error.toString());
            }
        }
    }

    private static GuidebookDefinition merge(ResourceManager manager, GuidebookDefinition book, Extension extension)
        throws IOException {
        var json = extension.json;
        var scope = Identifier.fromNamespaceAndPath(extension.id.getNamespace(), extension.book.getPath());
        var files = new GuidebookFiles(manager, scope, json);
        var chapters = new ArrayList<>(book.chapters());
        var ids = new HashSet<Identifier>();
        chapters.forEach(chapter -> chapter.entries().forEach(entry -> ids.add(entry.id())));
        if (extension.appendsEntries()) {
            if (json.has("chapters") || json.has("category_files") || !(json.has("entries") || json.has("entry_files"))) {
                throw new IllegalArgumentException("Expected only entries or entry_files with category");
            }
            var target = Identifier.parse(json.get("category").getAsString());
            var chapter = chapters.stream().filter(c -> c.id().equals(target)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown category " + target));
            var parent = styleJson(chapter.style().orElseGet(book::style));
            var nodes = files.entries(json, parent, files.extensionStyle(parent, json));
            var additions = GuidebookChapter.Entry.CODEC.listOf(0, 64).parse(JsonOps.INSTANCE, nodes).getOrThrow();
            var entries = new ArrayList<>(chapter.entries());
            entries.addAll(unique(additions, ids, extension));
            if (entries.size() > 64) throw new IllegalArgumentException("Too many entries in " + target);
            chapters.set(chapters.indexOf(chapter), new GuidebookChapter(target, chapter.title(), entries, chapter.style(), chapter.sidebarTitle()));
        } else {
            if (json.has("entries") || json.has("entry_files") || !(json.has("chapters") || json.has("category_files"))) {
                throw new IllegalArgumentException("Expected chapters or category_files");
            }
            var parent = styleJson(book.style());
            var nodes = files.chapters(json, parent, files.extensionStyle(parent, json));
            var additions = GuidebookChapter.CODEC.listOf(0, 32).parse(JsonOps.INSTANCE, nodes).getOrThrow();
            for (var chapter : additions) {
                if (chapters.stream().anyMatch(existing -> existing.id().equals(chapter.id()))) {
                    DiversityCore.LOGGER.warn("Skipping duplicate category {} in {}", chapter.id(), extension.id);
                    continue;
                }
                chapters.add(new GuidebookChapter(chapter.id(), chapter.title(), unique(chapter.entries(), ids, extension), chapter.style(), chapter.sidebarTitle()));
            }
            if (chapters.size() > 32) throw new IllegalArgumentException("Too many categories");
        }
        var result = new GuidebookDefinition(book.title(), book.subtitle(), book.author(), book.icon(), book.cover(),
            book.categories(), chapters, book.accent(), book.theme(), book.layout(), book.typography());
        if (GuidebookDefinition.CODEC.encodeStart(JsonOps.INSTANCE, result).getOrThrow().toString().length()
            > GuidebookOpenPayload.MAX_CHARACTERS) throw new IOException("Extended book exceeds snapshot size limit");
        return result;
    }

    private static JsonObject styleJson(GuidebookStyle style) {
        return GuidebookStyle.CODEC.encodeStart(JsonOps.INSTANCE, style).getOrThrow().getAsJsonObject();
    }

    private static List<GuidebookChapter.Entry> unique(List<GuidebookChapter.Entry> entries, Set<Identifier> ids,
                                                       Extension extension) {
        return entries.stream().filter(entry -> {
            if (ids.add(entry.id())) return true;
            DiversityCore.LOGGER.warn("Skipping duplicate entry {} in {}", entry.id(), extension.id);
            return false;
        }).toList();
    }
}
