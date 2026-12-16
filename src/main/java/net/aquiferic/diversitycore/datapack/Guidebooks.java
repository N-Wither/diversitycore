package net.aquiferic.diversitycore.datapack;

import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Optional;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.datapack.GuidebookChapter;
import net.aquiferic.diversitycore.api.datapack.GuidebookDefinition;
import net.aquiferic.diversitycore.api.datapack.GuidebookPageTypes;
import net.aquiferic.diversitycore.content.item.GuidebookItem;
import net.aquiferic.diversitycore.network.GuidebookOpenPayload;
import net.aquiferic.diversitycore.network.GuidebookActionPayload;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.HandlerThread;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Guidebooks {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DiversityCore.MODID);
    public static final DeferredItem<GuidebookItem> ITEM = ITEMS.registerItem("guidebook", GuidebookItem::new);

    private static final java.util.Map<Identifier, java.util.function.Predicate<ServerPlayer>> CONDITIONS =
        new java.util.concurrent.ConcurrentHashMap<>();

    private Guidebooks() {}

    /** 在模组初始化阶段注册服务端解锁条件。 */
    public static void registerCondition(Identifier id, java.util.function.Predicate<ServerPlayer> condition) {
        if (CONDITIONS.putIfAbsent(id, condition) != null) {
            throw new IllegalArgumentException("Duplicate guidebook condition " + id);
        }
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) ->
            event.registrar("1").optional().executesOn(HandlerThread.MAIN)
                .playToClient(GuidebookOpenPayload.TYPE, GuidebookOpenPayload.CODEC)
                .playToServer(GuidebookActionPayload.TYPE, GuidebookActionPayload.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) GuidebookInteractions.handle(player, payload);
                }));
    }

    public static ItemStack createStack(Identifier id) {
        var tag = new CompoundTag();
        tag.putString("book", id.toString());
        var stack = new ItemStack(ITEM.get());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static Optional<Identifier> stackBookId(ItemStack stack) {
        if (!stack.is(ITEM.get())) return Optional.empty();
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? Optional.empty() : data.copyTag().getString("book").filter(value -> !value.isBlank())
            .map(Identifier::tryParse);
    }

    /** 打开该玩家有权看到的当前书本快照。服务端线程调用。 */
    public static boolean open(ServerPlayer player, Identifier id) {
        if (!player.connection.hasChannel(GuidebookOpenPayload.TYPE)) return false;
        var source = DatapackDefinitions.books(player.level().getServer()).get(id);
        if (source == null) return false;
        var snapshot = snapshot(player, source);
        var encoded = GuidebookDefinition.CODEC.encodeStart(JsonOps.INSTANCE, snapshot).result();
        if (encoded.isEmpty()) return false;
        var document = encoded.orElseThrow().getAsJsonObject();
        GuidebookInteractions.close(player);
        if (player.connection.hasChannel(GuidebookActionPayload.TYPE)
            && snapshot.chapters().stream().flatMap(chapter -> chapter.entries().stream())
                .flatMap(entry -> entry.pages().stream()).anyMatch(GuidebookPageTypes::hasActions)) {
            document.addProperty("action_session", GuidebookInteractions.open(player, id, source, snapshot).toString());
        }
        String json = document.toString();
        if (json.length() > GuidebookOpenPayload.MAX_CHARACTERS && document.remove("action_session") != null) {
            GuidebookInteractions.close(player);
            json = document.toString();
        }
        if (json.length() > GuidebookOpenPayload.MAX_CHARACTERS) {
            GuidebookInteractions.close(player);
            DiversityCore.LOGGER.warn("Guidebook {} exceeds the encoded character limit", id);
            return false;
        }
        PacketDistributor.sendToPlayer(player, new GuidebookOpenPayload(id, json));
        return true;
    }

    /** 查找书本并移除玩家条件尚未满足的条目。 */
    public static GuidebookDefinition snapshot(ServerPlayer player, Identifier id) {
        var book = DatapackDefinitions.books(player.level().getServer()).get(id);
        return book == null ? null : snapshot(player, book);
    }

    private static GuidebookDefinition snapshot(ServerPlayer player, GuidebookDefinition book) {
        var chapters = book.chapters().stream().map(chapter -> new GuidebookChapter(chapter.id(), chapter.title(),
            chapter.entries().stream().filter(entry -> canRead(player, entry))
                .map(entry -> new GuidebookChapter.Entry(entry.id(), entry.title(), java.util.Optional.empty(), java.util.Optional.empty(),
                    entry.pages().stream().map(page -> resolvePage(player, page)).toList())).toList())).toList();
        return new GuidebookDefinition(book.title(), book.subtitle(), book.author(), book.icon(), book.cover(),
            List.of(), chapters, book.accent(), book.theme(), book.layout());
    }

    static boolean canRead(ServerPlayer player, GuidebookChapter.Entry entry) {
        return entry.requiredItem().map(required -> BuiltInRegistries.ITEM.getOptional(required).map(item ->
                player.getInventory().hasAnyMatching(stack -> stack.is(item))).orElse(false)).orElse(true)
            && entry.advancement().map(id -> {
                var advancement = player.level().getServer().getAdvancements().get(id);
                return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
            }).orElse(true)
            && entry.condition().map(condition -> {
                var predicate = CONDITIONS.get(condition);
                return predicate != null && predicate.test(player);
            }).orElse(true);
    }

    private static GuidebookChapter.Page resolvePage(ServerPlayer player, GuidebookChapter.Page page) {
        if (page.reference().isEmpty()) return page;
        if (page.type().equals("recipe") || page.type().equals("cooking")) return recipePage(player, page);
        if (!page.type().equals("entity")) return page;
        var entity = DatapackDefinitions.entities(player.level().getServer()).get(page.reference().orElseThrow());
        if (entity == null) return page;
        var details = new GuidebookChapter.EntitySummary(entity.name(), entity.health(), entity.damage(), entity.hostile());
        return new GuidebookChapter.Page(page.type(), page.text(), page.reference(), page.link(), page.url(),
            List.of(), java.util.Optional.empty(), java.util.Optional.of(new GuidebookChapter.EntityPreview(
                entity.model(), entity.texture(), entity.animations(), entity.height(), java.util.Optional.of(details))), page.images());
    }
    private static GuidebookChapter.Page recipePage(ServerPlayer player, GuidebookChapter.Page page) {
        var key = ResourceKey.create(Registries.RECIPE, page.reference().orElseThrow());
        var level = player.level();
        var recipe = level.recipeAccess().byKey(key);
        if (recipe.isEmpty()) return page;
        var context = SlotDisplayContext.fromLevel(level);
        for (var display : recipe.orElseThrow().value().display()) {
            if (!display.isEnabled(level.enabledFeatures())) continue;
            var ingredients = new java.util.ArrayList<Identifier>();
            if (display instanceof ShapedCraftingRecipeDisplay shaped && page.type().equals("recipe")) {
                if (shaped.width() > 3 || shaped.height() > 3) continue;
                for (int y = 0; y < shaped.height(); y++) {
                    for (int x = 0; x < 3; x++) {
                        ingredients.add(x < shaped.width() ? BuiltInRegistries.ITEM.getKey(
                            shaped.ingredients().get(y * shaped.width() + x).resolveForFirstStack(context).getItem())
                            : Identifier.withDefaultNamespace("air"));
                    }
                }
            } else if (display instanceof ShapelessCraftingRecipeDisplay shapeless && page.type().equals("recipe")) {
                shapeless.ingredients().stream().limit(9).map(slot -> BuiltInRegistries.ITEM.getKey(
                    slot.resolveForFirstStack(context).getItem())).forEach(ingredients::add);
            } else if (display instanceof FurnaceRecipeDisplay furnace && page.type().equals("cooking")) {
                ingredients.add(BuiltInRegistries.ITEM.getKey(furnace.ingredient().resolveForFirstStack(context).getItem()));
            } else continue;
            var result = display.result().resolveForFirstStack(context);
            if (result.isEmpty()) continue;
            return new GuidebookChapter.Page(page.type(), page.text(), page.reference(), page.link(), page.url(),
                ingredients, java.util.Optional.of(BuiltInRegistries.ITEM.getKey(result.getItem())), java.util.Optional.empty(),
                page.images(), result.getCount());
        }
        return page;
    }

}
