package net.aquiferic.diversitycore.datapack;

import com.google.gson.Gson;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.AbstractPackMetadataResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

/** A required bottom-priority pack of generated JSON defaults. Populate before publishing. */
public class GeneratedJsonPack extends AbstractPackMetadataResources implements PackResources, Pack.ResourcesSupplier {
    private static final Gson GSON = new Gson();
    private final PackType side;
    private final Map<Identifier, byte[]> files = new HashMap<>();

    protected GeneratedJsonPack(PackType side, String id, String title) {
        super(new PackLocationInfo(id, Component.literal(title), PackSource.DEFAULT, Optional.empty()));
        this.side = side;
    }

    protected final void put(Identifier id, Object json) {
        var path = id.withSuffix(".json");
        if (files.putIfAbsent(path, GSON.toJson(json).getBytes(StandardCharsets.UTF_8)) != null)
            throw new IllegalArgumentException("Duplicate generated resource " + path);
    }

    public final Pack pack() {
        return Pack.readMetaAndCreate(location(), this, side, new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
    }

    @Override public PackMetadataResources openMetadata(PackLocationInfo info) { return this; }
    @Override public Stream<PackResources> openResources(PackLocationInfo info, Pack.Metadata metadata) { return Stream.of(this); }
    @Override public void close() {}

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        if (path.length != 1 || !path[0].equals("pack.mcmeta")) return null;
        return () -> new ByteArrayInputStream("""
            {"pack":{"description":"DiversityCore defaults","min_format":[97,1],"max_format":[121,0]}}
            """.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
        byte[] data = files.get(id);
        return type == side && data != null ? () -> new ByteArrayInputStream(data) : null;
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == side ? files.keySet().stream().map(Identifier::getNamespace).collect(Collectors.toSet()) : Set.of();
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != side) return;
        files.forEach((id, bytes) -> {
            if (namespace.equals(id.getNamespace()) && (path.isEmpty() || id.getPath().startsWith(path + "/"))) {
                output.accept(id, () -> new ByteArrayInputStream(bytes));
            }
        });
    }
}
