package net.aquiferic.diversitycore.datapack;

import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Optional;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.datapack.GuidebookChapter;
import net.aquiferic.diversitycore.api.datapack.GuidebookDefinition;
import net.aquiferic.diversitycore.api.datapack.GuidebookPageTypes;
import net.aquiferic.diversitycore.api.datapack.GuidebookElement;
import net.aquiferic.diversitycore.api.datapack.GuidebookRecipe;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.item.crafting.display.StonecutterRecipeDisplay;
import net.aquiferic.diversitycore.content.item.GuidebookItem;
import net.aquiferic.diversitycore.network.GuidebookOpenPayload;
import net.aquiferic.diversitycore.network.GuidebookActionPayload;
import net.aquiferic.diversitycore.network.GuidebookReadPayload;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.registries.DeferredHolder;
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
    public static final Identifier MANUAL = Identifier.fromNamespaceAndPath(DiversityCore.MODID, "manual");
    private static final DeferredRegister.DataComponents COMPONENTS =
        DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, DiversityCore.MODID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Identifier>> LAST_READ_ENTRY =
        COMPONENTS.registerComponentType("last_read_entry", b -> b.persistent(Identifier.CODEC)
            .networkSynchronized(Identifier.STREAM_CODEC));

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
        COMPONENTS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) ->
            event.registrar("1").optional().executesOn(HandlerThread.MAIN)
                .playToClient(GuidebookOpenPayload.TYPE, GuidebookOpenPayload.CODEC)
                .playToServer(GuidebookReadPayload.TYPE, GuidebookReadPayload.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) GuidebookInteractions.remember(player, payload);
                })
                .playToServer(GuidebookActionPayload.TYPE, GuidebookActionPayload.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) GuidebookInteractions.handle(player, payload);
                }));
    }

    public static ItemStack createStack(Identifier id) {
        var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item instanceof GuidebookItem && item != ITEM.get()) return new ItemStack(item);
        var tag = new CompoundTag();
        tag.putString("book", id.toString());
        var stack = new ItemStack(ITEM.get());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static Optional<Identifier> stackBookId(ItemStack stack) {
        if (!(stack.getItem() instanceof GuidebookItem item)) return Optional.empty();
        if (item != ITEM.get()) return Optional.of(BuiltInRegistries.ITEM.getKey(item));
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? Optional.empty() : data.copyTag().getString("book").filter(value -> !value.isBlank())
            .map(Identifier::tryParse);
    }

    /** 打开该玩家有权看到的当前书本快照。服务端线程调用。 */
    public static boolean open(ServerPlayer player, Identifier id) {
        return open(player, id, null);
    }

    public static boolean open(ServerPlayer player, Identifier id, @org.jetbrains.annotations.Nullable InteractionHand hand) {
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
        if (hand != null && player.connection.hasChannel(GuidebookReadPayload.TYPE)) {
            var stack = player.getItemInHand(hand);
            var last = stack.get(LAST_READ_ENTRY.get());
            if (last != null && snapshot.chapters().stream().flatMap(c -> c.entries().stream()).anyMatch(e -> e.id().equals(last))) {
                document.addProperty("last_entry", last.toString());
            }
            document.addProperty("reading_session", GuidebookInteractions.startReading(player, id, source, snapshot, hand).toString());
        }
        String json = document.toString();
        if (json.length() > GuidebookOpenPayload.MAX_CHARACTERS) {
            GuidebookInteractions.close(player);
            document.remove("action_session");
            document.remove("reading_session");
            document.remove("last_entry");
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
                    entry.pages().stream().map(page -> resolvePage(player, page)).toList(), Optional.empty(), entry.style())).toList(),
            chapter.style(), chapter.sidebarTitle())).toList();
        return new GuidebookDefinition(book.title(), book.subtitle(), book.author(), book.icon(), book.cover(),
            List.of(), chapters, book.accent(), book.theme(), book.layout(), book.typography());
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
        boolean recipe = page.isRecipe();
        if (!recipe && page.elements().stream().noneMatch(e -> e.type().equals("recipe_view"))) return page;
        var elements = new java.util.ArrayList<GuidebookElement>();
        var display = recipe ? page.reference().flatMap(id -> resolveRecipe(player, id)) : Optional.<GuidebookRecipe>empty();
        for (var e : page.elements()) {
            elements.add(e.type().equals("recipe_view") ? new GuidebookElement(e.type(), e.id(), e.classes(), e.text(),
                e.reference(), e.style(), e.reference().flatMap(id -> resolveRecipe(player, id))) : e);
        }
        return new GuidebookChapter.Page(page.type(), page.text(), page.reference(), page.link(), page.url(),
            display.map(GuidebookRecipe::inputs).orElse(page.ingredients()), display.map(GuidebookRecipe::result).or(() -> page.result()),
            page.preview(), page.images(), display.map(GuidebookRecipe::count).orElse(page.resultCount()), page.data(), elements,
            display.flatMap(GuidebookRecipe::station), display.map(GuidebookRecipe::duration).orElse(0));
    }

    private static Optional<GuidebookRecipe> resolveRecipe(ServerPlayer player, Identifier id) {
        try {
            var level = player.level();
            var recipe = level.recipeAccess().byKey(ResourceKey.create(Registries.RECIPE, id));
            if (recipe.isEmpty()) return Optional.empty();
            var context = SlotDisplayContext.fromLevel(level);
            for (var display : recipe.get().value().display()) {
                if (!display.isEnabled(level.enabledFeatures())) continue;
                var inputs = new java.util.ArrayList<Identifier>();
                java.util.function.Consumer<net.minecraft.world.item.crafting.display.SlotDisplay> add =
                    slot -> inputs.add(BuiltInRegistries.ITEM.getKey(slot.resolveForFirstStack(context).getItem()));
                int duration = 0;
                if (display instanceof ShapedCraftingRecipeDisplay shaped) {
                    if (shaped.width() > 3 || shaped.height() > 3) continue;
                    for (int y = 0; y < shaped.height(); y++) {
                        for (int x = 0; x < 3; x++) {
                            if (x < shaped.width()) add.accept(shaped.ingredients().get(y * shaped.width() + x));
                            else inputs.add(Identifier.withDefaultNamespace("air"));
                        }
                    }
                } else if (display instanceof ShapelessCraftingRecipeDisplay shapeless) {
                    if (shapeless.ingredients().size() > 9) continue;
                    shapeless.ingredients().forEach(add);
                } else if (display instanceof FurnaceRecipeDisplay furnace) {
                    add.accept(furnace.ingredient());
                    duration = furnace.duration();
                } else if (display instanceof StonecutterRecipeDisplay cutter) {
                    add.accept(cutter.input());
                } else if (display instanceof SmithingRecipeDisplay smithing) {
                    add.accept(smithing.template());
                    add.accept(smithing.base());
                    add.accept(smithing.addition());
                } else continue;
                var output = display.result().resolveForFirstStack(context);
                if (output.isEmpty()) continue;
                var station = display.craftingStation().resolveForFirstStack(context);
                return Optional.of(new GuidebookRecipe(inputs, BuiltInRegistries.ITEM.getKey(output.getItem()), output.getCount(),
                    station.isEmpty() ? Optional.empty() : Optional.of(BuiltInRegistries.ITEM.getKey(station.getItem())), duration));
            }
        } catch (RuntimeException error) {
            DiversityCore.LOGGER.debug("No vanilla recipe display for {}", id, error);
        }
        return Optional.empty();
    }
}
