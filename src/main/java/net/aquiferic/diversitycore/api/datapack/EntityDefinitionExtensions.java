package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;

/** 在模组初始化阶段注册的类型化实体数据扩展。 */
public final class EntityDefinitionExtensions {
    static final Codec<Map<Identifier, Dynamic<?>>> CODEC =
        Codec.unboundedMap(Identifier.CODEC, Codec.PASSTHROUGH).validate(EntityDefinitionExtensions::validate);
    private static final Map<Identifier, Key<?>> TYPES = new ConcurrentHashMap<>();

    private EntityDefinitionExtensions() {}

    public static <T> Key<T> register(Identifier id, Codec<T> codec) {
        var key = new Key<>(id, java.util.Objects.requireNonNull(codec));
        if (TYPES.putIfAbsent(id, key) != null) throw new IllegalArgumentException("Duplicate entity extension " + id);
        return key;
    }

    private static DataResult<Map<Identifier, Dynamic<?>>> validate(Map<Identifier, Dynamic<?>> values) {
        if (values.size() > 32) return DataResult.error(() -> "Too many entity extensions");
        for (var entry : values.entrySet()) {
            var type = TYPES.get(entry.getKey());
            if (type == null) return DataResult.error(() -> "Unknown entity extension " + entry.getKey());
            var result = type.codec.parse(entry.getValue());
            if (result.error().isPresent()) {
                return DataResult.error(() -> entry.getKey() + ": " + result.error().orElseThrow().message());
            }
        }
        return DataResult.success(values);
    }

    public static final class Key<T> {
        private final Identifier id;
        private final Codec<T> codec;

        private Key(Identifier id, Codec<T> codec) {
            this.id = id;
            this.codec = codec;
        }

        public Identifier id() {
            return id;
        }

        public Optional<T> get(EntityDefinition definition) {
            return Optional.ofNullable(definition.extensions().get(id)).flatMap(value -> codec.parse(value).result());
        }
    }
}
