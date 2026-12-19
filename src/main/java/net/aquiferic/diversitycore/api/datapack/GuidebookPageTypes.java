package net.aquiferic.diversitycore.api.datapack;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** 在公共初始化阶段注册手册页面的扩展类型及数据验证器。 */
public final class GuidebookPageTypes {
    private static final Set<String> BUILT_INS =
        Set.of("text", "image", "item", "block", "recipe", "cooking", "entity", "gallery", "contents", "page_break", "recipe_view");
    private static final Map<Identifier, Function<GuidebookChapter.Page, DataResult<GuidebookChapter.Page>>> VALIDATORS =
        new ConcurrentHashMap<>();
    private static final Map<Identifier, Type<?>> TYPES = new ConcurrentHashMap<>();

    private GuidebookPageTypes() {}

    public static void register(Identifier id,
                                Function<GuidebookChapter.Page, DataResult<GuidebookChapter.Page>> validate) {
        Objects.requireNonNull(validate, "validate");
        if (VALIDATORS.putIfAbsent(id, validate) != null) {
            throw new IllegalArgumentException("Duplicate guidebook page type " + id);
        }
    }

    /** 同一页型需在客户端与服务端的公共初始化阶段注册。 */
    public static <T> Type<T> register(Identifier id, Codec<T> codec) {
        var type = new Type<>(Objects.requireNonNull(id), Objects.requireNonNull(codec));
        register(id, page -> type.decode(page).map(ignored -> page));
        TYPES.put(id, type);
        return type;
    }

    public record ActionContext<T>(ServerPlayer player, Identifier book, Identifier entry, int pageIndex, T data) {}

    public static final class Type<T> {
        private final Identifier id;
        private final Codec<T> codec;
        private final Map<Identifier, Action<T, ?>> actions = new ConcurrentHashMap<>();

        private Type(Identifier id, Codec<T> codec) {
            this.id = id;
            this.codec = codec;
        }

        public Identifier id() { return id; }

        public DataResult<T> decode(GuidebookChapter.Page page) {
            if (!id.toString().equals(page.type())) return DataResult.error(() -> "Expected page type " + id);
            var data = page.data();
            return data.isPresent() ? codec.parse(data.orElseThrow()) : DataResult.error(() -> "Missing data for " + id);
        }

        /** 权限回调在服务端线程运行，应检查外部目标、权限与距离。 */
        public <A> Action<T, A> registerAction(Identifier actionId, Codec<A> arguments,
                                              BiPredicate<ActionContext<T>, A> allowed, BiConsumer<ActionContext<T>, A> handler) {
            var action = new Action<>(this, Objects.requireNonNull(actionId), Objects.requireNonNull(arguments),
                Objects.requireNonNull(allowed), Objects.requireNonNull(handler));
            if (actions.putIfAbsent(actionId, action) != null) throw new IllegalArgumentException("Duplicate guidebook action " + actionId);
            return action;
        }

        private boolean dispatch(ServerPlayer player, Identifier book, Identifier entry, int pageIndex,
                                 GuidebookChapter.Page page, Identifier actionId, JsonElement arguments) {
            var action = actions.get(actionId);
            if (action == null) return false;
            return decode(page).result().map(data -> action.dispatch(new ActionContext<>(player, book, entry, pageIndex, data), arguments))
                .orElse(false);
        }
    }

    public static final class Action<T, A> {
        private final Type<T> type;
        private final Identifier id;
        private final Codec<A> arguments;
        private final BiPredicate<ActionContext<T>, A> allowed;
        private final BiConsumer<ActionContext<T>, A> handler;

        private Action(Type<T> type, Identifier id, Codec<A> arguments, BiPredicate<ActionContext<T>, A> allowed,
                       BiConsumer<ActionContext<T>, A> handler) {
            this.type = type;
            this.id = id;
            this.arguments = arguments;
            this.allowed = allowed;
            this.handler = handler;
        }

        public Type<T> type() { return type; }
        public Identifier id() { return id; }

        public DataResult<JsonElement> encode(A value) {
            return arguments.encodeStart(JsonOps.INSTANCE, value);
        }

        private boolean dispatch(ActionContext<T> context, JsonElement json) {
            var decoded = arguments.parse(JsonOps.INSTANCE, json).result();
            if (decoded.isEmpty() || !allowed.test(context, decoded.orElseThrow())) return false;
            handler.accept(context, decoded.orElseThrow());
            return true;
        }
    }

    /** 供已验证书本会话和条目权限的服务端路由调用。 */
    public static boolean dispatch(ServerPlayer player, Identifier book, Identifier entry, int pageIndex,
                                   GuidebookChapter.Page page, Identifier actionId, JsonElement arguments) {
        var id = Identifier.tryParse(page.type());
        var type = id == null ? null : TYPES.get(id);
        return type != null && type.dispatch(player, book, entry, pageIndex, page, actionId, arguments);
    }

    public static boolean hasActions(GuidebookChapter.Page page) {
        var id = Identifier.tryParse(page.type());
        var type = id == null ? null : TYPES.get(id);
        return type != null && !type.actions.isEmpty();
    }

    static DataResult<GuidebookChapter.Page> validate(GuidebookChapter.Page page) {
        if (page.type().equals("recipe_view") && page.reference().isEmpty()) {
            return DataResult.error(() -> "recipe_view requires a recipe reference");
        }
        if (BUILT_INS.contains(page.type())) return DataResult.success(page);
        var id = page.type().contains(":") ? Identifier.tryParse(page.type()) : null;
        var validator = id == null ? null : VALIDATORS.get(id);
        return validator == null ? DataResult.error(() -> "Unknown guidebook page type " + page.type())
            : validator.apply(page);
    }
}
