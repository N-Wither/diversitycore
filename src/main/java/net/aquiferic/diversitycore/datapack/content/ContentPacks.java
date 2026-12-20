package net.aquiferic.diversitycore.datapack.content;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.datapack.DefinitionJson;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.FolderRepositorySource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.validation.DirectoryValidator;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ContentPacks {
    private ContentPacks() {}

    /** 可在游戏启动后对单条声明做预检。组件注册表引用在绑定时校验。 */
    public static void validateDefinition(Identifier id, boolean block, com.google.gson.JsonObject definition) {
        ContentSpec.parse(id, block, definition);
    }

    private record Source(String name, Pack.ResourcesSupplier supplier) {
        Pack open(PackType type) {
            var location = new PackLocationInfo("diversitycore/content/" + name,
                Component.literal(name), PackSource.DEFAULT, Optional.empty());
            var pack = Pack.readMetaAndCreate(location, supplier, type,
                new PackSelectionConfig(true, Pack.Position.TOP, false));
            if (pack == null) throw new IllegalArgumentException("Invalid pack.mcmeta in " + name);
            return pack;
        }
    }

    public static void register(IEventBus bus) {
        var directory = FMLPaths.CONFIGDIR.get().resolve("diversitycore/packs");
        var sources = new ArrayList<Source>();
        try {
            Files.createDirectories(directory);
            FolderRepositorySource.discoverPacks(directory, new DirectoryValidator(path -> false),
                (path, supplier) -> sources.add(new Source(path.getFileName().toString(), supplier)));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + directory, e);
        }
        if (sources.isEmpty()) return;
        sources.sort(Comparator.comparing(Source::name));
        var specs = new TreeMap<Identifier, ContentSpec>();
        var origins = new TreeMap<Identifier, String>();
        for (var source : sources) read(source, specs, origins);

        var items = new TreeMap<String, DeferredRegister.Items>();
        var blocks = new TreeMap<String, DeferredRegister.Blocks>();
        specs.forEach((id, spec) -> {
            var itemRegistry = items.computeIfAbsent(id.getNamespace(), DeferredRegister::createItems);
            if (spec.block().isPresent()) {
                var block = spec.block().get();
                var registry = blocks.computeIfAbsent(id.getNamespace(), DeferredRegister::createBlocks);
                var holder = registry.registerBlock(id.getPath(), properties -> block.facing()
                    ? new ContentBlock.Facing(properties, block.shape()) : new ContentBlock(properties, block.shape()),
                    block::properties);
                itemRegistry.registerItem(id.getPath(), properties -> new BlockItem(holder.get(), properties),
                    properties -> spec.itemProperties(properties.useBlockDescriptionPrefix()));
            } else {
                itemRegistry.registerItem(id.getPath(), Item::new, spec::itemProperties);
            }
        });
        blocks.values().forEach(register -> register.register(bus));
        items.values().forEach(register -> register.register(bus));
        bus.addListener((net.neoforged.neoforge.event.ModifyDefaultComponentsEvent event) ->
            specs.forEach((id, spec) -> event.modify(BuiltInRegistries.ITEM.getOptional(id).orElseThrow(),
                (components, context, item) -> spec.bind(components, context))));
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            for (var spec : specs.values()) {
                if (spec.visible() && spec.tab().equals(event.getTabKey().identifier())) {
                    event.accept(BuiltInRegistries.ITEM.getValue(spec.id()));
                }
            }
        });
        bus.addListener((AddPackFindersEvent event) -> {
            var type = event.getPackType();
            // The pack retains this in-memory supplier, whose close() is a no-op.
            @SuppressWarnings("resource")
            var defaults = new ContentDefaults(type, specs.values()).pack();
            event.addRepositorySource(consumer -> {
                consumer.accept(defaults);
                for (var source : sources) consumer.accept(source.open(type));
            });
        });
        DiversityCore.LOGGER.info("Loaded {} item and block definitions from {}", specs.size(), directory);
    }

    private static void read(Source source, Map<Identifier, ContentSpec> specs, Map<Identifier, String> origins) {
        var type = PackType.SERVER_DATA;
        try (var layers = source.open(type).open()) {
            layers.forEach(layer -> {
                try (layer) {
                    for (String namespace : layer.getNamespaces(type)) {
                        for (String kind : List.of("items", "blocks")) {
                            readDirectory(source, layer, namespace, kind, specs, origins);
                        }
                    }
                }
            });
        }
    }

    private static void readDirectory(Source source, net.minecraft.server.packs.PackResources layer, String namespace, String kind, Map<Identifier, ContentSpec> specs, Map<Identifier, String> origins) {
        String prefix = "diversitycore/" + kind;
        layer.listResources(PackType.SERVER_DATA, namespace, prefix, (file, stream) -> {
            String path = file.getPath();
            if (!path.startsWith(prefix + "/") || !path.endsWith(".json")) return;
            String origin = source.name() + "/data/" + namespace + "/" + path;
            try {
                var id = file.withPath(path.substring(prefix.length() + 1, path.length() - 5));
                String previous = origins.putIfAbsent(id, origin);
                if (previous != null) throw new IllegalArgumentException("Duplicate " + id + " in " + previous);
                var json = DefinitionJson.read(new Resource(layer, stream)).getAsJsonObject();
                specs.put(id, ContentSpec.parse(id, kind.equals("blocks"), json));
            } catch (IOException | RuntimeException failure) {
                throw new IllegalArgumentException("Invalid content " + origin + ": " + failure.getMessage(), failure);
            }
        });
    }
}
