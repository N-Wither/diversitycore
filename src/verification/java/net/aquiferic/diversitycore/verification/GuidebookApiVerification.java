package net.aquiferic.diversitycore.verification;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.aquiferic.diversitycore.api.datapack.DatapackCatalog;
import net.aquiferic.diversitycore.api.datapack.GuidebookDefinition;
import net.aquiferic.diversitycore.api.datapack.GuidebookFlow;
import net.aquiferic.diversitycore.api.datapack.GuidebookPageTypes;
import net.aquiferic.diversitycore.api.datapack.GuidebookStructure;
import net.aquiferic.diversitycore.datapack.GuidebookInteractions;
import net.aquiferic.diversitycore.datapack.Guidebooks;
import net.aquiferic.diversitycore.network.GuidebookActionPayload;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class GuidebookApiVerification {
    private static final net.neoforged.neoforge.registries.DeferredRegister<java.util.function.Consumer<GameTestHelper>> FUNCTIONS =
        net.neoforged.neoforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.TEST_FUNCTION,
            "diversitycore_verification");
    private static final net.neoforged.neoforge.registries.DeferredHolder<java.util.function.Consumer<GameTestHelper>,
        java.util.function.Consumer<GameTestHelper>> TEST =
        FUNCTIONS.register("guidebook_api", () -> GuidebookApiVerification::verify);
    static final Identifier BOOK = id("split_book");
    private static final Identifier ENTRY = id("split_control");
    private static final Identifier ACCESS = id("guidebook_access");
    static final GuidebookPageTypes.Type<Integer> MACHINE = GuidebookPageTypes.register(id("machine_page"),
        Codec.intRange(1, 4).fieldOf("quota").codec());
    static final GuidebookPageTypes.Action<Integer, Integer> APPLY = MACHINE.registerAction(id("apply"), Codec.intRange(1, 4),
        (context, count) -> count <= context.data(), (context, count) -> {
            context.player().addTag("dcore_book_applied_" + count);
            context.player().sendSystemMessage(net.minecraft.network.chat.Component.literal("DCORE_GUIDEBOOK_APPLIED_" + count));
        });

    private GuidebookApiVerification() {}

    static void register(net.neoforged.bus.api.IEventBus bus) {
        FUNCTIONS.register(bus);
        GuidebookPageTypes.register(id("note"), page -> com.mojang.serialization.DataResult.success(page));
        bus.addListener((net.neoforged.neoforge.event.RegisterGameTestsEvent event) -> {
            var environment = event.registerEnvironment(id("guidebooks"));
            var data = new net.minecraft.gametest.framework.TestData<>(environment, id("empty"), 100, 0, true);
            event.registerTest(TEST.getId(), new net.minecraft.gametest.framework.FunctionGameTestInstance(TEST.key(), data));
        });
    }

    static void verify(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        verifyStructures(helper);
        var book = DatapackCatalog.book(server, BOOK).orElseThrow();
        var legacy = DatapackCatalog.book(server, id("journal")).orElseThrow();
        helper.assertValueEqual(legacy.theme(), net.aquiferic.diversitycore.api.datapack.GuidebookTheme.DEFAULT,
            "Legacy inline book keeps the default theme");
        helper.assertValueEqual(legacy.chapters().getFirst().entries().getLast().pages().getFirst().type(),
            id("note").toString(), "Legacy inline definition and custom page registration remain readable");
        var stack = DatapackCatalog.createBookStack(BOOK);
        helper.assertValueEqual(stack.getCount(), 1, "Book factory returns one item");
        helper.assertValueEqual(DatapackCatalog.bookId(stack).orElseThrow(), BOOK, "Book factory binds the existing item format");
        helper.assertTrue(DatapackCatalog.bookId(new ItemStack(Items.BOOK)).isEmpty(), "A vanilla book has no DiversityCore ID");
        helper.assertValueEqual(book.chapters().stream().map(chapter -> chapter.title()).toList(),
            List.of("Introduction", "Workshop"), "Referenced chapters follow inline chapters");
        var entries = book.chapters().getLast().entries();
        helper.assertValueEqual(entries.stream().map(entry -> entry.title()).toList(), List.of("Overview", "Control"),
            "Referenced entries follow inline entries");
        var control = entries.getLast().pages().getFirst();
        helper.assertValueEqual(MACHINE.decode(control).getOrThrow(), 2, "Split file supplies type-checked data");
        var mutable = (com.google.gson.JsonObject) control.data().orElseThrow().convert(JsonOps.INSTANCE).getValue();
        mutable.addProperty("quota", 4);
        helper.assertValueEqual(MACHINE.decode(control).getOrThrow(), 2, "Page data is protected from accessor mutation");
        helper.assertTrue(GuidebookDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
            {"schema":1,"title":"Bad","icon":"minecraft:book","cover":"test:cover",
             "chapters":[{"id":"test:chapter","title":"Chapter","entries":[{"id":"test:entry","title":"Entry",
             "pages":[{"type":"diversitycore_verification:machine_page","data":{"quota":99}}]}]}]}
            """)).error().isPresent(), "Invalid typed data rejects the definition");

        @SuppressWarnings("removal")
        var player = helper.makeMockServerPlayerInLevel();
        try {
            verifyManual(helper, player);
            var advancement = server.getAdvancements().get(ACCESS);
            var legacySnapshot = Guidebooks.snapshot(player, id("journal"));
            helper.assertValueEqual(legacySnapshot.chapters().getFirst().entries().size(), 1, "Legacy item gating still applies");
            var recipe = legacySnapshot.chapters().getFirst().entries().getFirst().pages().getFirst();
            helper.assertValueEqual(recipe.result().orElseThrow(), Identifier.withDefaultNamespace("oak_planks"), "Legacy recipe result");
            helper.assertValueEqual(recipe.resultCount(), 4, "Legacy recipe displays its actual yield");
            helper.assertTrue(advancement != null, "Fixture advancement loaded through the vanilla manager");
            player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT));
            var locked = Guidebooks.snapshot(player, BOOK);
            helper.assertValueEqual(locked.theme(), book.theme(), "Server sends theme IDs with the filtered snapshot");
            helper.assertTrue(locked.theme().background().isPresent() && locked.theme().border().isPresent()
                && locked.theme().navigationButton().isPresent(), "All three configurable theme slots load");
            helper.assertValueEqual(locked.chapters().getLast().entries().size(), 1, "Item alone cannot bypass the advancement");
            var lockedToken = GuidebookInteractions.open(player, BOOK, book, locked);
            player.getAdvancements().award(advancement, "manual");
            player.getInventory().setItem(0, ItemStack.EMPTY);
            helper.assertValueEqual(Guidebooks.snapshot(player, BOOK).chapters().getLast().entries().size(), 1,
                "Advancement alone cannot bypass the item condition");
            player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT));
            var unlocked = Guidebooks.snapshot(player, BOOK);
            helper.assertValueEqual(unlocked.chapters().getLast().entries().size(), 2, "Both conditions reveal the referenced entry");
            helper.assertTrue(unlocked.chapters().getLast().entries().getLast().advancement().isEmpty(),
                "Player snapshot strips advancement enforcement metadata");
            var encoded = GuidebookDefinition.CODEC.encodeStart(JsonOps.INSTANCE, unlocked).getOrThrow();
            helper.assertValueEqual(GuidebookDefinition.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow(), unlocked,
                "Typed page data survives the existing book snapshot wire format");
            helper.assertFalse(GuidebookInteractions.handle(player, request(lockedToken, 0, "2")),
                "An undisclosed entry cannot be invoked using an older snapshot");

            var token = GuidebookInteractions.open(player, BOOK, book, unlocked);
            helper.assertFalse(GuidebookInteractions.handle(player, request(UUID.randomUUID(), 0, "2")), "Forged token rejected");
            helper.assertFalse(GuidebookInteractions.handle(player, request(lockedToken, 0, "2")), "Replacing a session invalidates its token");
            helper.assertFalse(GuidebookInteractions.handle(player, request(token, 1, "2")), "Out-of-range page rejected");
            helper.assertFalse(GuidebookInteractions.handle(player,
                request(GuidebookInteractions.open(player, BOOK, book, unlocked), 0, "99")), "Action codec rejects invalid arguments");
            helper.assertFalse(GuidebookInteractions.handle(player,
                request(GuidebookInteractions.open(player, BOOK, book, unlocked), 0, "/* comment */2")), "Action requires strict JSON");
            helper.assertFalse(GuidebookInteractions.handle(player,
                request(GuidebookInteractions.open(player, BOOK, book, unlocked), 0, "3")), "Action guard rechecks server page data");
            token = GuidebookInteractions.open(player, BOOK, book, unlocked);
            player.getAdvancements().revoke(advancement, "manual");
            helper.assertFalse(GuidebookInteractions.handle(player, request(token, 0, "2")), "Revoked advancement invalidates action authority");
            player.getAdvancements().award(advancement, "manual");
            token = GuidebookInteractions.open(player, BOOK, book, unlocked);
            var request = request(token, 0, "2");
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(),
                net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
            try {
                GuidebookActionPayload.CODEC.encode(buffer, request);
                helper.assertValueEqual(GuidebookActionPayload.CODEC.decode(buffer), request, "Action packet round trips");
                buffer.clear();
                net.minecraft.core.UUIDUtil.STREAM_CODEC.encode(buffer, request.session());
                Identifier.STREAM_CODEC.encode(buffer, request.entry());
                buffer.writeVarInt(request.page());
                Identifier.STREAM_CODEC.encode(buffer, request.action());
                buffer.writeVarInt(GuidebookActionPayload.MAX_ARGUMENTS * 4 + 1);
                boolean rejected = false;
                try {
                    GuidebookActionPayload.CODEC.decode(buffer);
                } catch (io.netty.handler.codec.DecoderException expected) {
                    rejected = true;
                }
                helper.assertTrue(rejected, "Oversized action payload is rejected before reading its body");
            } finally {
                buffer.release();
            }
            helper.assertTrue(GuidebookInteractions.handle(player, request), "Authorized action runs");
            helper.assertTrue(player.entityTags().contains("dcore_book_applied_2"), "Handler receives verified arguments");
            helper.assertFalse(GuidebookInteractions.handle(player, request), "Duplicate request in the same tick is throttled");
            helper.succeed();
        } finally {
            server.getPlayerList().remove(player);
        }
    }

    private static void verifyStructures(GameTestHelper helper) {
        var book = DatapackCatalog.book(helper.getLevel().getServer(), id("structures")).orElseThrow();
        var elements = book.chapters().getFirst().entries().getFirst().pages().getFirst().elements();
        var inline = elements.getFirst().structure().orElseThrow();
        helper.assertValueEqual(elements.getLast().structure().orElseThrow(), inline, "NBT preserves coordinates and facing");
        var encoded = GuidebookDefinition.CODEC.encodeStart(JsonOps.INSTANCE, book).getOrThrow();
        helper.assertValueEqual(GuidebookDefinition.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow(), book,
                "Structure snapshot round trip");
        for (var invalid : java.util.List.of("Z.", "B", "B..")) {
            var bad = GuidebookStructure.CODEC.encodeStart(JsonOps.INSTANCE, inline).getOrThrow().getAsJsonObject();
            bad.getAsJsonArray("layers").get(1).getAsJsonArray().set(0, new com.google.gson.JsonPrimitive(invalid));
            helper.assertTrue(GuidebookStructure.CODEC.parse(JsonOps.INSTANCE, bad).isError(),
                    "Reject invalid row " + invalid);
        }
    }

    private static void verifyManual(GameTestHelper helper, net.minecraft.server.level.ServerPlayer player) {
        var stack = DatapackCatalog.createBookStack(Guidebooks.MANUAL);
        helper.assertTrue(stack.is(net.aquiferic.diversitycore.registry.ModItems.MANUAL.get()), "Manual has its own item");
        helper.assertValueEqual(DatapackCatalog.bookId(stack).orElseThrow(), Guidebooks.MANUAL, "Manual needs no custom data");
        var book = DatapackCatalog.book(helper.getLevel().getServer(), Guidebooks.MANUAL).orElseThrow();
        helper.assertValueEqual(book.chapters().size(), 2, "Foreign namespace contributes a chapter");
        helper.assertValueEqual(book.chapters().getFirst().entries().size(), 3, "Invalid extension is isolated");
        helper.assertTrue(book.layout().sidebar(), "Manual uses a persistent sidebar");
        var wrench = book.chapters().getFirst().entries().getLast();
        helper.assertValueEqual(GuidebookFlow.paginate(wrench).getFirst().size(), 2, "Adjacent content flows together");
        var broken = GuidebookDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
            {"schema":1,"title":"Flow","icon":"minecraft:book","cover":"test:cover",
             "chapters":[{"id":"test:c","title":"C","entries":[{"id":"test:e","title":"E",
             "pages":[{"text":"A"},{"type":"page_break"},{"text":"B","elements":[{"type":"page_break"},{"type":"text","text":"C"}]},
             {"type":"diversitycore_verification:machine_page","data":{"quota":1}}]}]}]}
            """)).getOrThrow();
        var flow = GuidebookFlow.paginate(broken.chapters().getFirst().entries().getFirst());
        helper.assertValueEqual(flow.size(), 3, "Both section and inline breaks split the flow");
        helper.assertValueEqual(flow.getLast().getLast().sourceIndex(), 3, "Actions still use source indices");
        var elements = wrench.pages().getFirst().elements();
        var note = elements.getLast().resolve(book.layout().rules());
        helper.assertValueEqual(note.number("padding", 0), 4, "Last class wins over earlier class");
        helper.assertValueEqual(note.color("color", 0), 0xff155959, "ID selector resolves");
        helper.assertValueEqual(elements.get(3).resolve(book.layout().rules()).number("margin-top", 0), 4,
            "Inline property overrides type rule");
        helper.assertTrue(GuidebookDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
            {"schema":1,"title":"Bad","icon":"minecraft:book","cover":"test:cover",
             "chapters":[{"id":"test:c","title":"C","entries":[{"id":"test:e","title":"E",
             "pages":[{"elements":[{"type":"text","id":"x"},{"type":"note","id":"x"}]}]}]}]}
            """)).error().isPresent(), "Element IDs must be unique on the page");
        var garden = book.chapters().getLast();
        var leaf = garden.style().orElseThrow();
        helper.assertValueEqual(leaf.layout().width(), 410, "Reusable sheet supplies dimensions");
        helper.assertValueEqual(leaf.theme().paperColor().orElseThrow(), 0xeef1dc, "Category palette");
        helper.assertValueEqual(garden.entries().stream().map(entry -> entry.id().toString()).toList(),
            List.of("field_notes:carrot", "pantry:soup", "diversitycore_verification:displays", "diversitycore_verification:secret"),
            "Resolve category first, append by priority, skip duplicate entry only");
        helper.assertTrue(garden.entries().getFirst().style().isEmpty(), "Sibling inherits its category unchanged");
        var soup = garden.entries().get(1).style().orElseThrow();
        helper.assertValueEqual(soup.layout().width(), 340, "Extension changes width independently");
        helper.assertValueEqual(soup.layout().regions(), leaf.layout().regions(), "Regions survive partial overrides");
        helper.assertValueEqual(soup.typography().align(), "center", "Extension alignment");
        helper.assertValueEqual(soup.typography().lineHeight(), 16, "Entry overrides line height");
        helper.assertValueEqual(soup.typography().padding(), 10, "Entry inherits category padding");
        helper.assertTrue(soup.typography().bold(), "Bold survives cascade");
        var secret = garden.entries().getLast().style().orElseThrow();
        helper.assertTrue(secret.layout().regions().isEmpty() && secret.theme().background().isEmpty(),
            "Explicit auto and none reset inherited regions and textures");
        var snapshot = Guidebooks.snapshot(player, Guidebooks.MANUAL);
        var view = snapshot.chapters().getFirst().entries().getLast().pages().getLast();
        helper.assertValueEqual(view.recipeDisplay().orElseThrow().result(), Identifier.parse("diversitycore:wrench"),
            "Recipe view resolves an ordinary crafting display by ID");
        var visible = snapshot.chapters().getLast().entries();
        helper.assertValueEqual(visible.size(), 3, "Hidden extension entry removed");
        helper.assertTrue(visible.get(1).pages().getFirst().result().isPresent(), "Extended recipe resolves");
        var displays = GuidebookFlow.paginate(visible.getLast());
        helper.assertValueEqual(displays.size(), 4, "Manual break markers survived recipe resolution");
        helper.assertValueEqual(displays.getFirst().getFirst().page().recipeDisplay().orElseThrow().result(),
            Identifier.withDefaultNamespace("glass"), "Furnace recipe inferred from ID");
        helper.assertValueEqual(displays.getFirst().getLast().page().recipeDisplay().orElseThrow().count(), 2,
            "Stonecutting quantity");
        helper.assertValueEqual(displays.get(1).getFirst().page().elements().getFirst().display().orElseThrow().inputs().size(),
            3, "Inline smithing view has template, base and addition");
        helper.assertTrue(displays.get(2).getFirst().page().elements().getFirst().display().isEmpty(),
            "Missing recipe remains available for viewer lookup or inline error");
        var wire = GuidebookDefinition.CODEC.encodeStart(JsonOps.INSTANCE, snapshot).getOrThrow();
        helper.assertFalse(wire.toString().contains("secret"), "Hidden styles are not disclosed");
        helper.assertValueEqual(GuidebookDefinition.CODEC.parse(JsonOps.INSTANCE, wire).getOrThrow(), snapshot,
            "Styles and book contents survive the snapshot codec");
    }

    private static GuidebookActionPayload request(UUID session, int page, String arguments) {
        return new GuidebookActionPayload(session, ENTRY, page, APPLY.id(), arguments);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("diversitycore_verification", path);
    }
}
