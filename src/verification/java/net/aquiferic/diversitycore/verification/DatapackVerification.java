package net.aquiferic.diversitycore.verification;

import java.util.function.Consumer;
import net.aquiferic.diversitycore.api.datapack.DatapackCatalog;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.aquiferic.diversitycore.datapack.DatapackEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.aquiferic.diversitycore.datapack.DatapackDefinitions;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

final class DatapackVerification {
    private static final String MOD_ID = "diversitycore_verification";
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS =
        DeferredRegister.create(Registries.TEST_FUNCTION, MOD_ID);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> TEST =
        FUNCTIONS.register("datapack_definitions", () -> DatapackVerification::verify);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> EGG =
        FUNCTIONS.register("datapack_egg_and_loot", () -> DatapackVerification::eggAndLoot);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> GUIDEBOOK =
        FUNCTIONS.register("guidebook_snapshot", () -> DatapackVerification::guidebook);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> GUIDEBOOK_API =
        FUNCTIONS.register("guidebook_api", () -> GuidebookApiVerification::verify);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> BEHAVIOR =
        FUNCTIONS.register("datapack_behavior", () -> DatapackVerification::behavior);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> NATURAL =
        FUNCTIONS.register("natural_datapack_spawn", () -> DatapackVerification::naturalSpawn);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> COMBAT =
        FUNCTIONS.register("datapack_neutral_combat", () -> DatapackVerification::neutralCombat);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> COMMAND =
        FUNCTIONS.register("datapack_spawn_command_and_payload", () -> DatapackVerification::commandAndPayload);

    private static volatile boolean catalogStarted;
    private static final net.aquiferic.diversitycore.api.datapack.EntityDefinitionExtensions.Key<Integer> TEST_EXTENSION =
        net.aquiferic.diversitycore.api.datapack.EntityDefinitionExtensions.register(
            Identifier.fromNamespaceAndPath(MOD_ID, "rank"), com.mojang.serialization.Codec.intRange(1, 10));

    private DatapackVerification() {}

    static void register(IEventBus bus) {
        FUNCTIONS.register(bus);
        java.util.Objects.requireNonNull(GuidebookApiVerification.MACHINE);
        net.aquiferic.diversitycore.api.datapack.GuidebookPageTypes.register(
            Identifier.fromNamespaceAndPath(MOD_ID, "note"), page -> page.text().isBlank()
                ? com.mojang.serialization.DataResult.error(() -> "Verification note requires text")
                : com.mojang.serialization.DataResult.success(page));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((DatapackCatalog.LifecycleEvent event) -> {
            if (event.phase() == DatapackCatalog.LifecycleEvent.Phase.STARTED) {
                catalogStarted = DatapackCatalog.entity(event.server(), Identifier.fromNamespaceAndPath(MOD_ID, "spirit")).isPresent();
            }
        });
        bus.addListener(DatapackVerification::tests);
    }

    private static void tests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(Identifier.fromNamespaceAndPath(MOD_ID, "datapacks"));
        var data = new TestData<>(environment, Identifier.fromNamespaceAndPath(MOD_ID, "empty"), 100, 0, true);
        event.registerTest(TEST.getId(), new FunctionGameTestInstance(TEST.key(), data));
        event.registerTest(EGG.getId(), new FunctionGameTestInstance(EGG.key(), data));
        event.registerTest(GUIDEBOOK.getId(), new FunctionGameTestInstance(GUIDEBOOK.key(), data));
        event.registerTest(GUIDEBOOK_API.getId(), new FunctionGameTestInstance(GUIDEBOOK_API.key(), data));
        event.registerTest(BEHAVIOR.getId(), new FunctionGameTestInstance(BEHAVIOR.key(), data));
        event.registerTest(NATURAL.getId(), new FunctionGameTestInstance(NATURAL.key(), data));
        event.registerTest(COMBAT.getId(), new FunctionGameTestInstance(COMBAT.key(), data));
        event.registerTest(COMMAND.getId(), new FunctionGameTestInstance(COMMAND.key(), data));
    }

    private static void verify(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        helper.assertTrue(catalogStarted, "Catalog startup notification exposes the applied snapshot");
        var entity = DatapackDefinitions.entities(server).get(Identifier.fromNamespaceAndPath(MOD_ID, "spirit"));
        helper.assertTrue(entity != null, "Valid entity definition should load");
        helper.assertValueEqual(entity.health(), 32.0, "Health");
        helper.assertValueEqual(TEST_EXTENSION.get(entity).orElseThrow(), 3, "Typed third-party entity extension");
        helper.assertValueEqual(entity.movementSpeed(), 0.25, "Default movement speed");
        helper.assertFalse(DatapackDefinitions.entities(server).containsKey(
            Identifier.fromNamespaceAndPath(MOD_ID, "bad_schema")), "Unsupported schema should be skipped");
        var book = DatapackDefinitions.books(server).get(Identifier.fromNamespaceAndPath(MOD_ID, "journal"));
        helper.assertTrue(book != null, "Valid book definition should load");
        helper.assertValueEqual(book.title(), "Verification journal", "Book title");
        var id = Identifier.fromNamespaceAndPath(MOD_ID, "spirit");
        var level = helper.getLevel();
        var position = net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1)));
        var dragonId = Identifier.parse("diversitycore:thunder_ridge");
        var dragon = net.aquiferic.diversitycore.datapack.DatapackEntities.spawn(
            level, dragonId, position, net.minecraft.world.entity.EntitySpawnReason.COMMAND).orElseThrow();
        helper.assertValueEqual(dragon.getHealth(), 96.0F, "Built-in dragon health");
        dragon.discard();
        var spawned = net.aquiferic.diversitycore.datapack.DatapackEntities.spawn(
            level, id, position, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        helper.assertTrue(spawned.isPresent(), "Defined entity can spawn in loaded space");
        var mob = spawned.orElseThrow();
        helper.assertValueEqual(DatapackCatalog.logicalEntityId(mob).orElseThrow(), id, "Logical entity ID");
        helper.assertValueEqual(mob.getHealth(), 32.0F, "Spawn health follows entity definition");
        helper.assertValueEqual(mob.getScale(), 1.25F, "Scale applied to the spawned carrier");
        helper.assertValueEqual(mob.getEyeHeight(), 1.25F, "Configured eye height scales with the carrier");
        helper.assertValueEqual(mob.visualScale(), 0.75F, "Independent render scale");
        helper.assertTrue(mob.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN),
            "Initial equipment applied to the configured slot");
        mob.setHealth(12.0F);
        var reporter = net.minecraft.util.ProblemReporter.DISCARDING;
        var output = net.minecraft.world.level.storage.TagValueOutput.createWithContext(reporter, level.registryAccess());
        mob.saveWithoutId(output);
        var restored = net.aquiferic.diversitycore.datapack.DatapackEntities.CARRIER.get()
            .create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
        restored.load(net.minecraft.world.level.storage.TagValueInput.create(reporter, level.registryAccess(), output.buildResult()));
        helper.assertValueEqual(restored.logicalId().orElseThrow(), id, "Logical entity ID survives saving and loading");
        helper.assertValueEqual(restored.getHealth(), 12.0F, "Loading does not heal the entity");
        helper.assertValueEqual(restored.visualScale(), 0.75F, "Render scale survives saving and loading");
        helper.assertTrue(restored.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN),
            "Native equipment survives saving and loading");
        mob.discard();
        helper.succeed();
    }
    private static void eggAndLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var local = new BlockPos(1, 1, 1);
        helper.setBlock(local, Blocks.STONE);
        var block = helper.absolutePos(local);
        var hit = new BlockHitResult(Vec3.atCenterOf(block).add(0, 0.5, 0), Direction.UP, block, false);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var dragonId = Identifier.parse("diversitycore:thunder_ridge");
        var generated = DatapackCatalog.spawnEgg(level.getServer(), dragonId).orElseThrow();
        helper.assertValueEqual(generated.get(DataComponents.ITEM_MODEL),
            Identifier.parse("diversitycore:thunder_ridge_spawn_egg"), "Custom egg model");
        helper.assertTrue(generated.getItem().useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND,
            generated, hit)).consumesAction(), "Automatically generated egg spawns the dragon");
        var dragon = level.getEntitiesOfClass(DatapackMob.class, new AABB(block.above())).getFirst();
        helper.assertValueEqual(dragon.logicalId().orElseThrow(), dragonId, "Generated egg binds correct ID");
        dragon.discard();
        helper.assertTrue(DatapackCatalog.spawnEgg(level.getServer(), Identifier.parse(MOD_ID + ":missing")).isEmpty(),
            "Unknown definitions cannot create eggs");
        var egg = new ItemStack(DatapackEntities.SPAWN_EGG.get(), 2);
        var tag = new CompoundTag();
        tag.putString("entity", MOD_ID + ":missing");
        egg.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        var context = new UseOnContext(level, player, InteractionHand.MAIN_HAND, egg, hit);
        helper.assertFalse(egg.getItem().useOn(context).consumesAction(), "Unknown entity egg must fail");
        helper.assertValueEqual(egg.getCount(), 2, "Invalid egg must not be consumed");
        tag.putString("entity", MOD_ID + ":spirit");
        egg.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        helper.assertTrue(egg.getItem().useOn(context).consumesAction(), "Defined egg spawns an entity");
        helper.assertValueEqual(egg.getCount(), 1, "Only a successful egg use consumes an item");
        var bounds = new AABB(block.above()).inflate(0.5);
        var mobs = level.getEntitiesOfClass(DatapackMob.class, bounds);
        helper.assertValueEqual(mobs.size(), 1, "Spawn egg created exactly one carrier");
        var mob = mobs.getFirst();
        helper.assertValueEqual(mob.logicalId().orElseThrow().getPath(), "spirit", "Egg preserves the logical ID");
        mob.hurtServer(level, level.damageSources().generic(), 1000);
        helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, bounds,
            item -> item.getItem().is(Items.GLOW_BERRIES)).size() == 1, "Death generated configured vanilla loot");
        helper.succeed();
    }

    private static void guidebook(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockServerPlayerInLevel();
        try {
            var bookId = Identifier.fromNamespaceAndPath(MOD_ID, "journal");
            var snapshot = net.aquiferic.diversitycore.datapack.Guidebooks.snapshot(player, bookId);
            var entries = snapshot.chapters().getFirst().entries();
            helper.assertValueEqual(entries.size(), 1, "Locked content is omitted on the server");
            helper.assertValueEqual(entries.getFirst().pages().getFirst().result().orElseThrow(),
                Identifier.withDefaultNamespace("oak_planks"), "Recipe output is resolved on the server");
            helper.assertValueEqual(entries.getFirst().pages().getFirst().resultCount(), 4, "Crafting yield survives the snapshot");
            var entityPage = entries.getFirst().pages().get(1);
            helper.assertValueEqual(entityPage.text(), "@verification.journal.spirit", "Localized text is kept as a separate key");
            var summary = entityPage.preview().orElseThrow().summary().orElseThrow();
            helper.assertValueEqual(summary.name(), "Verification spirit", "The preview provides the entity's name independently");
            helper.assertValueEqual(summary.health(), 32.0, "Preview summary includes the entity's current definition");
            var codec = net.aquiferic.diversitycore.api.datapack.GuidebookDefinition.CODEC;
            var json = codec.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, snapshot).getOrThrow();
            helper.assertValueEqual(codec.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow(),
                snapshot, "Resolved count and summary survive the client wire round trip");
            player.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
            var unlocked = net.aquiferic.diversitycore.datapack.Guidebooks.snapshot(player, bookId);
            helper.assertValueEqual(unlocked.chapters().getFirst().entries().size(), 2, "Possession unlocks entry");
            helper.assertValueEqual(unlocked.chapters().getFirst().entries().getLast().pages().getFirst().type(),
                MOD_ID + ":note", "Registered extension page survives the server snapshot");
            helper.assertTrue(net.aquiferic.diversitycore.datapack.Guidebooks.snapshot(player,
                Identifier.fromNamespaceAndPath(MOD_ID, "missing")) == null, "Unknown books cannot open");
            helper.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static void behavior(GameTestHelper helper) {
        var level = helper.getLevel();
        var logical = Identifier.fromNamespaceAndPath(MOD_ID, "behavior_test");
        var mob = DatapackEntities.CARRIER.get().create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        var wispId = Identifier.parse("diversitycore_example:jade_wisp");
        mob.initialize(wispId, DatapackDefinitions.entities(level.getServer()).get(wispId));
        var programConfig = DatapackDefinitions.entities(level.getServer()).get(wispId).effectiveBehavior().program().orElseThrow();
        var calm = programConfig.phases().get("calm");
        var day = new net.aquiferic.diversitycore.api.datapack.BehaviorProgram.Inputs(1, true, false, false, 0);
        var night = new net.aquiferic.diversitycore.api.datapack.BehaviorProgram.Inputs(1, false, false, false, 60);
        helper.assertValueEqual(calm.tree().evaluate(day), 6, "Sequence combines two goals");
        helper.assertValueEqual(calm.tree().evaluate(night), 4, "Selector falls back at night");
        helper.assertValueEqual(programConfig.phases().get("recover").next("recover", night), "calm", "Timed transition");
        mob.setHealth(2);
        mob.tick();
        helper.assertValueEqual(mob.phase(), "panic", "Low health stage");
        mob.setHealth(12);
        mob.tick();
        helper.assertValueEqual(mob.phase(), "recover", "Recovery stage");
        var installed = mob.getGoalSelector().getAvailableGoals();
        helper.assertTrue(installed.stream().map(goal -> goal.getPriority()).collect(java.util.stream.Collectors.toSet())
            .containsAll(java.util.Set.of(1, 3, 6)), "Data pack installs all three behavior priorities");
        var rules = net.aquiferic.diversitycore.api.datapack.EntityBehavior.CODEC;
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var program = com.google.gson.JsonParser.parseString("""
            {"goals":[{"provider":"diversitycore:avoid_player","priority":1,"max_health":0.3},
                      {"provider":"diversitycore:wander","priority":6,"activity":"night"}]}
            """);
        helper.assertValueEqual(rules.parse(ops, program).getOrThrow().goals().size(), 2, "Composite AI rules");
        program.getAsJsonObject().getAsJsonArray("goals").get(0).getAsJsonObject().addProperty("min_health", 0.7);
        helper.assertTrue(rules.parse(ops, program).error().isPresent(), "Inverted health range rejected");
        String template = """
            {"schema":1,"name":"Behavior test","movement_speed":0.4,
             "model":"verification:test","texture":"verification:test","animations":"verification:test",
             "behavior":{"provider":"diversitycore:%s","navigation":"%s","detection_range":30,
                         "armor":4,"fire_immune":true,"persistent":true}}
            """;
        for (var config : java.util.List.of(
            new String[]{"wander", "flying", "FlyingPathNavigation", "WaterAvoidingRandomFlyingGoal"},
            new String[]{"wander", "aquatic", "WaterBoundPathNavigation", "RandomSwimmingGoal"},
            new String[]{"avoid_player", "ground", "GroundPathNavigation", "AvoidEntityGoal"},
            new String[]{"follow_player", "ground", "GroundPathNavigation", "FollowPlayerGoal"},
            new String[]{"neutral", "ground", "GroundPathNavigation", "MeleeAttackGoal"},
            new String[]{"stationary", "ground", "GroundPathNavigation", "FloatGoal"})) {
            var json = com.google.gson.JsonParser.parseString(template.formatted(config[0], config[1]));
            var definition = net.aquiferic.diversitycore.api.datapack.EntityDefinition.CODEC
                .parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
            mob.initialize(logical, definition);
            helper.assertValueEqual(mob.getNavigation().getClass().getSimpleName(), config[2], "Navigation");
            helper.assertTrue(mob.getGoalSelector().getAvailableGoals().stream().anyMatch(wrapper -> {
                var type = wrapper.getGoal().getClass();
                return type.getSimpleName().equals(config[3])
                    || type.isAnonymousClass() && type.getSuperclass().getSimpleName().equals(config[3]);
            }), "Expected goal installed for " + config[0]);
            helper.assertValueEqual(mob.canBreatheUnderwater(), config[1].equals("aquatic"), "Aquatic breathing");
            helper.assertValueEqual(mob.isNoGravity(), config[1].equals("flying"), "Flying gravity");
            helper.assertValueEqual(mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR),
                4.0, "Configured armor");
            helper.assertTrue(mob.fireImmune() && mob.requiresCustomPersistence(), "Environmental and persistence settings");
        }
        helper.assertValueEqual(mob.getGoalSelector().getAvailableGoals().size(), 1, "Stationary has no movement goals");
        var nightHunter = net.aquiferic.diversitycore.api.datapack.EntityDefinition.CODEC.parse(
            com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("""
            {"schema":1,"name":"Night hunter","category":"monster","model":"verification:test",
             "texture":"verification:test","animations":"verification:test",
             "behavior":{"provider":"diversitycore:melee","target_priority":7,"activity":"night"}}
            """)).getOrThrow();
        helper.assertValueEqual(nightHunter.effectiveCategory(), net.minecraft.world.entity.MobCategory.MONSTER,
            "Explicit logical category");
        var nightBehavior = nightHunter.effectiveBehavior();
        helper.assertValueEqual(nightBehavior.activity().getSerializedName(), "night", "Activity period");
        net.aquiferic.diversitycore.api.datapack.EntityBehaviorProviders.find(nightBehavior.provider()).install(mob, nightBehavior,
            new net.aquiferic.diversitycore.api.datapack.EntityBehaviorProviders.Goals() {
                @Override public void goal(int priority, net.minecraft.world.entity.ai.goal.Goal goal) {}
                @Override public void target(int priority, net.minecraft.world.entity.ai.goal.Goal goal) {
                    helper.assertValueEqual(priority, 7, "Melee provider uses the configured target priority");
                }
            });
        helper.succeed();
    }

    private static void naturalSpawn(GameTestHelper helper) {
        var level = helper.getLevel();
        var rules = level.getGameRules();
        var key = net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS;
        boolean previous = rules.get(key);
        var test = helper.absolutePos(BlockPos.ZERO);
        var center = new BlockPos((test.getX() & ~15) + 8, 33, (test.getZ() & ~15) + 8);
        var original = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        var bounds = new AABB(center).inflate(8);
        var random = net.minecraft.util.RandomSource.create(1234);
        try {
            rules.set(key, true, level.getServer());
            for (var block : BlockPos.betweenClosed(center.offset(-4, -1, -4), center.offset(4, -1, 4))) {
                original.put(block.immutable(), level.getBlockState(block));
                level.setBlockAndUpdate(block, Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
            }
            helper.assertValueEqual(level.getBiome(center).unwrapKey().orElseThrow().identifier(),
                Identifier.withDefaultNamespace("desert"), "Flat test biome");
            helper.assertTrue(level.getMaxLocalRawBrightness(center) > 0, "Lit spawning area");
            helper.assertValueEqual(net.aquiferic.diversitycore.datapack.NaturalDatapackSpawns.attemptAt(level, center, random),
                2, "Weighted production candidate created its two-member group");
            helper.assertValueEqual(net.aquiferic.diversitycore.datapack.NaturalDatapackSpawns.attemptAt(level, center, random),
                1, "Capped high-weight species does not starve the competing definition");
            helper.assertValueEqual(net.aquiferic.diversitycore.datapack.NaturalDatapackSpawns.attemptAt(level, center, random),
                0, "Both local population limits are enforced");
            var population = level.getEntitiesOfClass(DatapackMob.class, bounds);
            helper.assertValueEqual(population.stream().filter(mob -> mob.logicalId().orElseThrow().getPath()
                .equals("spawn_primary")).count(), 2L, "Primary species capped at two");
            helper.assertValueEqual(population.stream().filter(mob -> mob.logicalId().orElseThrow().getPath()
                .equals("spawn_secondary")).count(), 1L, "Rejected dimensions, biomes, light, height and substrate did not spawn");
            var unloaded = center.offset(4096, 0, 4096);
            helper.assertFalse(level.hasChunkAt(unloaded), "Distant column begins unloaded");
            helper.assertValueEqual(net.aquiferic.diversitycore.datapack.NaturalDatapackSpawns.attemptAt(level, unloaded, random),
                0, "Unloaded columns reject spawning");
            helper.assertFalse(level.hasChunkAt(unloaded), "Sampling does not load the distant column");
            helper.succeed();
        } finally {
            level.getEntitiesOfClass(DatapackMob.class, bounds).forEach(DatapackMob::discard);
            original.forEach(level::setBlockAndUpdate);
            rules.set(key, previous, level.getServer());
        }
    }

    private static void neutralCombat(GameTestHelper helper) {
        var level = helper.getLevel();
        for (int x = 1; x < 4; x++) helper.setBlock(new BlockPos(x, 1, 1), Blocks.STONE);
        var mob = helper.spawn(DatapackEntities.CARRIER.get(), new BlockPos(1, 2, 1));
        var opponent = helper.spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, new BlockPos(2, 2, 1));
        opponent.setNoAi(true);
        var definition = net.aquiferic.diversitycore.api.datapack.EntityDefinition.CODEC.parse(
            com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("""
            {"schema":1,"name":"Retaliation probe","health":32,"damage":5,
             "model":"verification:test","texture":"verification:test","animations":"verification:test",
             "behavior":{"provider":"diversitycore:neutral","attack_range":3,
                         "attack_cooldown":40,"persistent":true}}
            """)).getOrThrow();
        mob.initialize(Identifier.fromNamespaceAndPath(MOD_ID, "neutral_combat_probe"), definition);
        var firstHitAt = new long[]{-1};
        var firstHealth = new float[1];
        float originalHealth = opponent.getHealth();
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(mob.getTarget() == null, "Neutral mob does not acquire an unprovoked target");
            mob.hurtServer(level, level.damageSources().mobAttack(opponent), 1);
            helper.succeedWhen(() -> {
                helper.assertTrue(mob.getTarget() == opponent, "Attacker is selected as retaliation target");
                long now = level.getGameTime();
                if (firstHitAt[0] < 0 && opponent.getHealth() < originalHealth) {
                    firstHitAt[0] = now;
                    firstHealth[0] = opponent.getHealth();
                }
                helper.assertTrue(firstHitAt[0] >= 0, "Retaliation dealt damage");
                boolean secondHit = opponent.getHealth() < firstHealth[0];
                if (secondHit && now - firstHitAt[0] < 40) helper.fail("Second hit was earlier than the configured cooldown");
                helper.assertTrue(secondHit, "Waiting for a second melee hit after the configured cooldown");
                mob.discard();
                opponent.discard();
            });
        });
    }

    private static void commandAndPayload(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var block = helper.absolutePos(new BlockPos(1, 2, 1));
        var admin = server.createCommandSourceStack().withLevel(level).withPosition(Vec3.atBottomCenterOf(block))
            .withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS);
        var normal = admin.withPermission(net.minecraft.server.permissions.PermissionSet.NO_PERMISSIONS);
        helper.assertTrue(dispatcher.getRoot().getChild("divr").getChild("wsit") != null, "Existing /divr wsit preserved");
        String root = "divr entity spawn ";
        String spirit = MOD_ID + ":spirit";
        rejectCommand(helper, dispatcher, normal, root + spirit);
        rejectCommand(helper, dispatcher, admin, root + MOD_ID + ":missing");
        rejectCommand(helper, dispatcher, admin, root + "bad^id");
        rejectCommand(helper, dispatcher, admin, root + spirit + " 30000000 200 30000000");
        var suggestions = dispatcher.getCompletionSuggestions(dispatcher.parse(root + MOD_ID + ":spi", admin)).join();
        helper.assertTrue(suggestions.getList().stream().anyMatch(item -> item.getText().equals(spirit)),
            "Dispatcher suggests the logical ID to an administrator");
        try {
            helper.assertValueEqual(dispatcher.execute(root + spirit, admin), 1, "Authorized command spawns entity");
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException failure) {
            helper.fail("Valid spawn command was rejected: " + failure.getMessage());
        }
        level.getEntitiesOfClass(DatapackMob.class, new AABB(block).inflate(1)).forEach(DatapackMob::discard);

        var id = Identifier.fromNamespaceAndPath(MOD_ID, "journal");
        var raw = io.netty.buffer.Unpooled.buffer();
        try {
            var buf = new net.minecraft.network.RegistryFriendlyByteBuf(raw, level.registryAccess(),
                net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
            var payload = new net.aquiferic.diversitycore.network.GuidebookOpenPayload(id, "{}");
            var codec = net.aquiferic.diversitycore.network.GuidebookOpenPayload.CODEC;
            codec.encode(buf, payload);
            helper.assertValueEqual(codec.decode(buf), payload, "Guidebook packet round trips");
            buf.clear();
            Identifier.STREAM_CODEC.encode(buf, id);
            buf.writeVarInt(200_000);
            boolean rejected = false;
            try {
                codec.decode(buf);
            } catch (io.netty.handler.codec.DecoderException expected) {
                rejected = true;
            }
            helper.assertTrue(rejected, "Packet decoder rejects oversized length before reading the content");
        } finally {
            raw.release();
        }
        helper.succeed();
    }

    private static void rejectCommand(GameTestHelper helper,
        com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack> dispatcher,
        net.minecraft.commands.CommandSourceStack source, String command) {
        try {
            dispatcher.execute(command, source);
            helper.fail("Dispatcher accepted invalid or unauthorized command: " + command);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) {
            // Brigadier rejected the request before any entity was created.
        }
    }

}
