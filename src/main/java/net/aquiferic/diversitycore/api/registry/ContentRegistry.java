package net.aquiferic.diversitycore.api.registry;

import com.google.common.base.Suppliers;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.aquiferic.diversitycore.api.loot.FruitTreeHarvestLootFactory;
import net.aquiferic.diversitycore.api.machine.MachineDefinition;
import net.aquiferic.diversitycore.api.machine.MachineEntry;
import net.aquiferic.diversitycore.client.FluidModels;
import net.aquiferic.diversitycore.content.block.MachineBlock;
import net.aquiferic.diversitycore.content.blockentity.MachineBlockEntity;
import net.aquiferic.diversitycore.content.block.BerryBushBlock;
import net.aquiferic.diversitycore.content.block.CropPlantBlock;
import net.aquiferic.diversitycore.content.block.FruitLeavesBlock;
import net.aquiferic.diversitycore.content.block.FruitTreeSaplingBlock;
import net.aquiferic.diversitycore.content.block.FruitingVineBlock;
import net.aquiferic.diversitycore.content.block.HangingVineBodyBlock;
import net.aquiferic.diversitycore.content.block.HangingVineHeadBlock;
import net.aquiferic.diversitycore.content.block.SimpleCropPlantBlock;
import net.aquiferic.diversitycore.content.block.WaterCropPlantBlock;
import net.aquiferic.diversitycore.util.QS;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * During mod construction, declare contents first, then invoke {@link #register(IEventBus)} to bind.
 * The constructor saves resource info when submits, actual game objects are created by NeoForge during register event.
 */
public final class ContentRegistry {
    private final String namespace;
    private final DeferredRegister.Items itemRegister;
    private final DeferredRegister.Blocks blockRegister;
    private final DeferredRegister<BlockEntityType<?>> machineTypes;
    private final DeferredRegister<Fluid> fluidRegister;
    private final DeferredRegister<FluidType> fluidTypeRegister;
    private final Items items = new Items();
    private final Blocks blocks = new Blocks();
    private final Crops crops = new Crops();
    private final Machines machines = new Machines();
    private final Fluids fluids = new Fluids();
    private final Set<String> fluidNames = new HashSet<>();
    private final List<FluidDefinition> fluidDefinitions = new ArrayList<>();
    private final Map<Identifier, MachineEntry> machineEntries = new LinkedHashMap<>();
    private final Set<Identifier> customBlockModels = new HashSet<>();
    private final ContentTags tags = new ContentTags(this);
    private final List<CropDefinition> cropDefinitions = new ArrayList<>();
    private final List<SimpleCropDefinition> simpleCropDefinitions = new ArrayList<>();
    private final List<BerryBushDefinition> berryBushDefinitions = new ArrayList<>();
    private final List<VineDefinition> vineDefinitions = new ArrayList<>();
    private final List<HangingVineDefinition> hangingVineDefinitions = new ArrayList<>();
    private final List<FruitTreeDefinition> fruitTreeDefinitions = new ArrayList<>();
    private final Set<String> itemNames = new HashSet<>();
    private final Set<String> blockNames = new HashSet<>();
    private final List<ItemDefinition> itemDefinitions = new ArrayList<>();
    private final List<BlockDefinition> blockDefinitions = new ArrayList<>();
    private boolean bound;

    public ContentRegistry(String namespace) {
        this.namespace = Identifier.fromNamespaceAndPath(namespace, "validation").getNamespace();
        itemRegister = DeferredRegister.createItems(namespace);
        blockRegister = DeferredRegister.createBlocks(namespace);
        machineTypes = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, namespace);
        fluidRegister = DeferredRegister.create(Registries.FLUID, namespace);
        fluidTypeRegister = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, namespace);
    }

    public Items items() {
        return items;
    }

    public Blocks blocks() {
        return blocks;
    }

    public Crops crops() { return crops; }
    public Machines machines() { return machines; }
    public Fluids fluids() { return fluids; }
    public List<FluidDefinition> fluidDefinitions() { return List.copyOf(fluidDefinitions); }
    public boolean hasCustomBlockModel(Identifier blockId) { return customBlockModels.contains(blockId); }

    public ContentTags tags() { return tags; }

    public List<CropDefinition> cropDefinitions() { return List.copyOf(cropDefinitions); }
    public List<SimpleCropDefinition> simpleCropDefinitions() { return List.copyOf(simpleCropDefinitions); }
    public List<BerryBushDefinition> berryBushDefinitions() { return List.copyOf(berryBushDefinitions); }
    public List<VineDefinition> vineDefinitions() { return List.copyOf(vineDefinitions); }
    public List<HangingVineDefinition> hangingVineDefinitions() { return List.copyOf(hangingVineDefinitions); }
    public List<FruitTreeDefinition> fruitTreeDefinitions() { return List.copyOf(fruitTreeDefinitions); }

    public String namespace() {
        return namespace;
    }

    public List<ItemDefinition> itemDefinitions() {
        return List.copyOf(itemDefinitions);
    }

    public List<BlockDefinition> blockDefinitions() {
        return List.copyOf(blockDefinitions);
    }

    /** Includes generated BlockItems in content declaration order. */
    @SuppressWarnings("unchecked")
    public List<DeferredItem<? extends Item>> creativeItems() {
        return itemRegister.getEntries().stream().<DeferredItem<? extends Item>>map(holder -> (DeferredItem<? extends Item>) holder).toList();
    }

    public void register(IEventBus bus) {
        ensureOpen();
        Objects.requireNonNull(bus, "bus");
        bound = true;
        blockRegister.register(bus);
        itemRegister.register(bus);
        if (!fluidDefinitions.isEmpty()) {
            fluidRegister.register(bus);
            fluidTypeRegister.register(bus);
            if (FMLEnvironment.getDist().isClient()) FluidModels.register(bus, this);
        }
        if (!machineEntries.isEmpty()) {
            machineTypes.register(bus);
            bus.addListener(this::registerMachineCapabilities);
        }
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(this::validateCropSeeds));
    }

    private void registerMachineCapabilities(RegisterCapabilitiesEvent event) {
        for (var entry : machineEntries.values()) {
            if (!entry.definition().slots().isEmpty()) {
                event.registerBlockEntity(Capabilities.Item.BLOCK, entry.blockEntity().get(), MachineBlockEntity::itemPort);
            }
            if (entry.definition().acceptsEnergy() || entry.definition().suppliesEnergy()) {
                event.registerBlockEntity(Capabilities.Energy.BLOCK, entry.blockEntity().get(), MachineBlockEntity::energyPort);
            }
        }
    }

    MachineEntry addMachine(MachineBuilder builder, MachineDefinition definition,
            Consumer<BlockBehaviour.Properties> properties,
            java.util.function.BiFunction<BlockBehaviour.Properties, Supplier<MachineEntry>, MachineBlock> blockFactory,
            boolean customModel, boolean wrenchSupport) {
        ensureOpen();
        String path = definition.id().getPath();
        checkAvailable(blockNames, path, "machine block");
        checkAvailable(itemNames, path, "machine item");
        var block = blockRegister.registerBlock(path, p -> blockFactory.apply(p, () -> machineEntries.get(definition.id())), () -> {
                var settings = BlockBehaviour.Properties.of().strength(3.5F, 6).requiresCorrectToolForDrops();
                properties.accept(settings);
                return settings;
            });
        var item = itemRegister.registerSimpleBlockItem(path, block);
        var type = machineTypes.register(path, () ->
            new BlockEntityType<MachineBlockEntity>(
                (pos, state) -> ((MachineBlock) state.getBlock()).newBlockEntity(pos, state), block.get()));
        var entry = new MachineEntry(definition, block, item, type);
        machineEntries.put(definition.id(), entry);
        blockNames.add(path);
        itemNames.add(path);
        if (customModel) customBlockModels.add(definition.id());
        var pickaxe = QS.blt("minecraft:mineable/pickaxe");
        var tags = wrenchSupport
            ? Set.of(pickaxe, QS.blt("diversitycore:wrench_rotatable"), QS.blt("diversitycore:wrench_breakable"))
            : Set.of(pickaxe);
        blockDefinitions.add(new BlockDefinition(block, item, builder.texture, Map.copyOf(builder.names), tags, Set.of()));
        return entry;
    }

    void ensureOpen() {
        if (bound) {
            throw new IllegalStateException("Content declarations are closed for " + namespace);
        }
    }

    Identifier id(String path) {
        if (Objects.requireNonNull(path, "path").isEmpty() || path.indexOf(':') >= 0) {
            throw new IllegalArgumentException("Expected a non-empty path without a namespace: " + path);
        }
        return Identifier.fromNamespaceAndPath(namespace, path);
    }

    <T extends Item> DeferredItem<T> addItem(ItemBuilder<T> builder) {
        ensureOpen();
        String path = builder.id.getPath();
        checkAvailable(itemNames, path, "item");
        DeferredItem<T> holder = itemRegister.registerItem(path, builder.factory, builder::createProperties);
        itemNames.add(path);
        itemDefinitions.add(new ItemDefinition(holder, builder.texture, builder.model,
                Map.copyOf(builder.names), Set.copyOf(builder.tags)));
        return holder;
    }

    <T extends Block> DeferredBlock<T> addBlock(BlockBuilder<T> builder) {
        ensureOpen();
        String path = builder.id.getPath();
        checkAvailable(blockNames, path, "block");
        // Check the item ID before queuing the block to avoid partially registered declarations.
        if (builder.hasItem) {
            checkAvailable(itemNames, path, "block item");
        }
        DeferredBlock<T> holder = blockRegister.registerBlock(path, builder.factory, builder::createProperties);
        DeferredItem<BlockItem> item = null;
        blockNames.add(path);
        if (builder.hasItem) {
            item = itemRegister.registerSimpleBlockItem(path, holder);
            itemNames.add(path);
        }
        blockDefinitions.add(new BlockDefinition(holder, item, builder.texture,
                Map.copyOf(builder.names), Set.copyOf(builder.tags), Set.copyOf(builder.itemTags)));
        return holder;
    }

    FluidEntry addFluid(FluidBuilder builder) {
        ensureOpen();
        String path = builder.id.getPath();
        String flowingPath = "flowing_" + path;
        String bucketPath = path + "_bucket";
        checkAvailable(fluidNames, path, "fluid");
        checkAvailable(fluidNames, flowingPath, "flowing fluid");
        if (builder.hasBlock) checkAvailable(blockNames, path, "fluid block");
        if (builder.hasBucket) checkAvailable(itemNames, bucketPath, "fluid bucket");

        // Liquid block state caches read light emission before NeoForge registers fluid types.
        var fluidType = Suppliers.memoize(builder::createType);
        var type = fluidTypeRegister.register(path, fluidType);
        var properties = new BaseFlowingFluid.Properties(type,
                DeferredHolder.create(Registries.FLUID, builder.id),
                DeferredHolder.create(Registries.FLUID, id(flowingPath)))
                .tickRate(builder.tickRate)
                .slopeFindDistance(builder.slopeFindDistance)
                .levelDecreasePerBlock(builder.levelDecreasePerBlock);
        var source = fluidRegister.register(path, () -> new BaseFlowingFluid.Source(properties));
        var flowing = fluidRegister.register(flowingPath, () -> new BaseFlowingFluid.Flowing(properties));
        fluidNames.add(path);
        fluidNames.add(flowingPath);

        Optional<DeferredBlock<LiquidBlock>> block = Optional.empty();
        if (builder.hasBlock) {
            var holder = blockRegister.registerBlock(path, p -> new LiquidBlock(source.get(), p),
                    () -> BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.WATER)
                            .lightLevel(state -> fluidType.get().getLightLevel()));
            properties.block(holder);
            block = Optional.of(holder);
            blockNames.add(path);
        }

        Optional<DeferredItem<BucketItem>> bucket = Optional.empty();
        if (builder.hasBucket) {
            var holder = itemRegister.registerItem(bucketPath, p -> new BucketItem(source.get(), p),
                    () -> new Item.Properties().stacksTo(1)
                            .craftRemainder(net.minecraft.world.item.Items.BUCKET));
            properties.bucket(holder);
            bucket = Optional.of(holder);
            itemNames.add(bucketPath);
        }

        if (builder.existingBlock != null) properties.block(builder.existingBlock);
        if (builder.existingBucket != null) properties.bucket(builder.existingBucket);

        var entry = new FluidEntry(type, source, flowing, block, bucket);
        fluidDefinitions.add(new FluidDefinition(entry, builder.texture, builder.flowingTexture,
                builder.tint, Optional.ofNullable(builder.bucketTexture), Map.copyOf(builder.names),
                builder.hasBucket ? Map.copyOf(builder.bucketNames) : Map.of(), Set.copyOf(builder.tags)));
        return entry;
    }

    CropEntry addCrop(CropBuilder builder) {
        ensureOpen();
        var settings = builder.settings();
        var textures = builder.textures(false);
        var upperTextures = builder.harvestMode == null ? List.<Identifier>of() : builder.textures(true);
        String path = builder.id.getPath();
        // Validate every generated ID before mutating either deferred register.
        checkAvailable(blockNames, path, "crop block");
        if (builder.harvestMode != null) checkAvailable(blockNames, path + "_top", "crop upper block");
        if (builder.existingProduce == null) checkAvailable(itemNames, path, "crop produce");
        if (!builder.selfSeeded && builder.existingSeed == null) checkAvailable(itemNames, path + "_seeds", "crop seed");
        var root = blockRegister.registerBlock(path,
            p -> settings.shallowWater() ? new WaterCropPlantBlock(p, settings, () -> builder.entry)
                : new CropPlantBlock(p, settings, false, () -> builder.entry), builder::createProperties);
        blockNames.add(path);
        Optional<DeferredBlock<CropPlantBlock>> upper = Optional.empty();
        if (builder.harvestMode != null) {
            upper = Optional.of(blockRegister.registerBlock(path + "_top",
                p -> new CropPlantBlock(p, settings, true, () -> builder.entry), builder::createProperties));
            blockNames.add(path + "_top");
        }
        var produce = builder.existingProduce != null ? builder.existingProduce : addItem(builder.produceBuilder);
        var seed = builder.selfSeeded ? produce : builder.existingSeed != null ? builder.existingSeed : addItem(builder.seedBuilder);
        builder.entry = new CropEntry(root, upper, seed, produce);
        cropDefinitions.add(new CropDefinition(builder.entry, settings, textures, upperTextures,
            builder.names, builder.tags, builder.produceCount, builder.bonusSeedTrials, builder.model, Optional.ofNullable(builder.loot), builder.textureRatio));
        return builder.entry;
    }

    SimpleCropEntry addSimpleCrop(SimpleCropBuilder builder) {
        ensureOpen();
        String path = builder.id.getPath();
        checkAvailable(blockNames, path, "crop block");
        if (builder.existingProduce == null) checkAvailable(itemNames, path, "crop produce");
        if (!builder.selfSeeded && builder.existingSeed == null) checkAvailable(itemNames, path + "_seeds", "crop seed");
        var block = blockRegister.registerBlock(path,
                p -> new SimpleCropPlantBlock(p, () -> builder.entry.seed().get()), builder::createProperties);
        blockNames.add(path);
        var produce = builder.existingProduce != null ? builder.existingProduce : addItem(builder.produceBuilder);
        var seed = builder.selfSeeded ? produce : builder.existingSeed != null ? builder.existingSeed : addItem(builder.seedBuilder);
        builder.entry = new SimpleCropEntry(block, seed, produce);
        simpleCropDefinitions.add(new SimpleCropDefinition(builder.entry, builder.textures(),
                builder.model, builder.names, builder.tags, Optional.ofNullable(builder.loot), builder.textureRatio));
        return builder.entry;
    }

    BerryBushEntry addBerryBush(BerryBushBuilder builder) {
        ensureOpen();
        String path = builder.id.getPath();
        checkAvailable(blockNames, path, "berry bush block");
        checkAvailable(itemNames, builder.berryBuilder.id.getPath(), "berry item");
        var harvest = ResourceKey.create(Registries.LOOT_TABLE, builder.id.withPrefix("harvest/"));
        boolean hurtsEntity = builder.hurtsEntity;
        var block = blockRegister.registerBlock(path, p -> new BerryBushBlock(p, hurtsEntity, harvest),
                () -> BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH));
        blockNames.add(path);
        builder.entry = new BerryBushEntry(block, addItem(builder.berryBuilder));
        berryBushDefinitions.add(new BerryBushDefinition(builder.entry, builder.texture, Map.copyOf(builder.names),
                Optional.ofNullable(builder.produce)));
        return builder.entry;
    }

    VineEntry addVine(VineBuilder builder) {
        ensureOpen();
        String path = builder.id.getPath();
        String berryPath = builder.berryBuilder.id.getPath();
        checkAvailable(blockNames, path, "vine block");
        checkAvailable(itemNames, path, "vine item");
        checkAvailable(itemNames, berryPath, "vine berry");
        if (path.equals(berryPath)) {
            throw new IllegalArgumentException("A surface vine's planting items need distinct IDs: " + builder.id);
        }

        var harvest = ResourceKey.create(Registries.LOOT_TABLE, builder.id.withPrefix("harvest/"));
        var support = builder.support;
        var block = blockRegister.registerBlock(path, p -> new FruitingVineBlock(p, support, harvest),
                () -> BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.VINE));
        blockNames.add(path);
        var itemBuilder = new ItemBuilder<Item>(this, builder.id, p -> new BlockItem(block.get(), p.useBlockDescriptionPrefix()));
        var item = addItem(itemBuilder.texture(builder.texture));
        builder.entry = new VineEntry(block, item, addItem(builder.berryBuilder));
        vineDefinitions.add(new VineDefinition(builder.entry, builder.texture, Map.copyOf(builder.names)));
        return builder.entry;
    }

    HangingVineEntry addHangingVine(HangingVineBuilder builder) {
        ensureOpen();
        String path = builder.id.getPath();
        String bodyPath = path + "_plant";
        checkAvailable(blockNames, path, "hanging vine head");
        checkAvailable(blockNames, bodyPath, "hanging vine body");
        checkAvailable(itemNames, builder.berryBuilder.id.getPath(), "hanging vine berry");

        var harvest = ResourceKey.create(Registries.LOOT_TABLE, builder.id.withPrefix("harvest/"));
        var support = builder.support;
        int maxAge = builder.maxAge;
        boolean allowManualExtension = builder.allowManualExtension;
        var lightMode = builder.lightMode;
        var nonSturdySupport = builder.nonSturdySupport;
        var trellisSupports = builder.trellisSupports;
        var head = blockRegister.registerBlock(path,
                p -> trellisSupports == null
                        ? new HangingVineHeadBlock(p, () -> builder.entry.body().get(), support, nonSturdySupport,
                                harvest, maxAge, allowManualExtension)
                        : new HangingVineHeadBlock.WithCanopy(p, () -> builder.entry.body().get(), support, nonSturdySupport,
                                harvest, maxAge, allowManualExtension, trellisSupports),
                () -> BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.CAVE_VINES)
                        .lightLevel(lightMode::lightEmission));
        var body = blockRegister.registerBlock(bodyPath, p -> trellisSupports == null
                        ? new HangingVineBodyBlock(p, head) : new HangingVineBodyBlock.WithCanopy(p, head),
                () -> BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.CAVE_VINES_PLANT)
                        .lightLevel(lightMode::lightEmission));
        blockNames.add(path);
        blockNames.add(bodyPath);
        builder.entry = new HangingVineEntry(head, body, addItem(builder.berryBuilder));
        hangingVineDefinitions.add(new HangingVineDefinition(builder.entry, builder.texture, Map.copyOf(builder.names)));
        return builder.entry;
    }

    FruitTreeEntry addFruitTree(FruitTreeBuilder builder) {
        ensureOpen();
        if (builder.trunk == null || builder.leaves == null) {
            throw new IllegalArgumentException("Fruit trees require a trunk and leaves: " + builder.fruit.id);
        }
        String fruitPath = builder.fruit.id.getPath();
        String saplingPath = builder.id.getPath();
        var leavesId = builder.fruit.id.withSuffix("_fruit_leaves");
        checkAvailable(blockNames, saplingPath, "fruit tree sapling");
        checkAvailable(blockNames, leavesId.getPath(), "fruit tree leaves");
        checkAvailable(itemNames, saplingPath, "fruit tree sapling item");
        if (builder.existingFruit == null) checkAvailable(itemNames, fruitPath, "fruit item");

        var feature = ResourceKey.create(Registries.FEATURE, builder.fruit.id.withSuffix("_tree"));
        var trunk = builder.trunk;
        var baseLeaves = builder.leaves;
        var fruit = builder.existingFruit != null ? builder.existingFruit : addItem(builder.fruit);
        ResourceKey<LootTable> harvest = builder.harvestLoot == null ? null
                : ResourceKey.create(Registries.LOOT_TABLE, builder.fruit.id.withPrefix("harvest/"));
        var sapling = blockRegister.registerBlock(saplingPath, p -> new FruitTreeSaplingBlock(p, feature),
                () -> BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.OAK_SAPLING));
        var saplingItem = itemRegister.registerSimpleBlockItem(saplingPath, sapling);
        var leaves = blockRegister.registerBlock(leavesId.getPath(),
                p -> new FruitLeavesBlock(p, baseLeaves.get(), fruit, harvest),
                () -> {
                    var base = baseLeaves.get();
                    return BlockBehaviour.Properties.ofFullCopy(base).overrideLootTable(base.getLootTable());
                });
        blockNames.add(saplingPath);
        blockNames.add(leavesId.getPath());
        itemNames.add(saplingPath);

        var entry = new FruitTreeEntry(fruit, sapling, saplingItem, leaves, feature);
        fruitTreeDefinitions.add(new FruitTreeDefinition(entry, trunk, baseLeaves, builder.shape, builder.texture,
                builder.overlay, Map.copyOf(builder.names), Optional.ofNullable(builder.customShape), builder.placement,
                Optional.ofNullable(builder.harvestLoot)));
        return entry;
    }

    /** Called after both registries are populated; also useful to validate declarations during datagen. */
    public void validateCropSeeds() {
        for (var definition : simpleCropDefinitions) {
            var entry = definition.entry();
            if (!(entry.seed().get() instanceof BlockItem item) || item.getBlock() != entry.block().get()) {
                throw new IllegalStateException("Crop seed must be a BlockItem that plants " + entry.block().getId());
            }
            Objects.requireNonNull(entry.produce().get(), "Crop produce");
        }
        for (var definition : cropDefinitions) {
            var entry = definition.entry();
            if (!(entry.seed().get() instanceof BlockItem item) || item.getBlock() != entry.block().get()) {
                throw new IllegalStateException("Crop seed must be a BlockItem that plants " + entry.block().getId());
            }
            Objects.requireNonNull(entry.produce().get(), "Crop produce");
        }
    }

    public final class Fluids {
        private Fluids() {}

        public FluidBuilder create(String path) {
            return createThin(path);
        }

        public FluidBuilder createThin(String path) {
            ensureOpen();
            return new FluidBuilder(ContentRegistry.this, id(path), false);
        }

        public FluidBuilder createThick(String path) {
            ensureOpen();
            return new FluidBuilder(ContentRegistry.this, id(path), true);
        }
    }

    public final class Machines {
        private Machines() {}

        public MachineBuilder create(String path) {
            ensureOpen();
            return new MachineBuilder(ContentRegistry.this, id(path));
        }
    }

    public final class Crops {
        private Crops() {}

        public CropBuilder create(String path) {
            ensureOpen();
            return new CropBuilder(ContentRegistry.this, id(path));
        }

        public SimpleCropBuilder createSimple(String path) {
            ensureOpen();
            return new SimpleCropBuilder(ContentRegistry.this, id(path));
        }

        /** Creates a bush and its plantable berry using paths in this registry's namespace. */
        public BerryBushBuilder createBerryBush(String blockPath, String berryItemPath) {
            ensureOpen();
            return new BerryBushBuilder(ContentRegistry.this, id(blockPath), id(berryItemPath));
        }

        public VineBuilder createVine(String blockPath, String berryItemPath) {
            ensureOpen();
            return new VineBuilder(ContentRegistry.this, id(blockPath), id(berryItemPath));
        }

        public HangingVineBuilder createHangingVine(String blockPath, String berryItemPath) {
            ensureOpen();
            return new HangingVineBuilder(ContentRegistry.this, id(blockPath), id(berryItemPath));
        }

        public FruitTreeBuilder createFruitTree(String fruitPath) {
            ensureOpen();
            return new FruitTreeBuilder(ContentRegistry.this, id(fruitPath));
        }
    }

    private void checkAvailable(Set<String> names, String path, String kind) {
        if (names.contains(path)) {
            throw new IllegalArgumentException("Duplicate " + kind + " ID: " + id(path));
        }
    }

    public final class Items {
        private Items() {
        }

        public ItemBuilder<Item> create(String path) {
            return create(path, Item::new);
        }

        public <T extends Item> ItemBuilder<T> create(String path, Function<Item.Properties, T> factory) {
            ensureOpen();
            return new ItemBuilder<>(ContentRegistry.this, id(path), Objects.requireNonNull(factory));
        }
    }

    public final class Blocks {
        private Blocks() {
        }

        public BlockBuilder<Block> create(String path) {
            return create(path, Block::new);
        }

        public <T extends Block> BlockBuilder<T> create(String path, Function<BlockBehaviour.Properties, T> factory) {
            ensureOpen();
            return new BlockBuilder<>(ContentRegistry.this, id(path), Objects.requireNonNull(factory));
        }
    }

    public record FluidDefinition(FluidEntry entry, Identifier stillTexture, Identifier flowingTexture,
            int tint, Optional<Identifier> bucketTexture, Map<String, String> names, Map<String, String> bucketNames,
            Set<TagKey<Fluid>> tags) {
        public FluidDefinition(FluidEntry entry, Identifier stillTexture, Identifier flowingTexture, int tint,
                Optional<Identifier> bucketTexture, Map<String, String> names, Map<String, String> bucketNames) {
            this(entry, stillTexture, flowingTexture, tint, bucketTexture, names, bucketNames, Set.of());
        }
    }

    public record ItemDefinition(DeferredItem<? extends Item> holder, Identifier texture,
            ItemModelType model, Map<String, String> names, Set<TagKey<Item>> tags) {
    }

    public record BerryBushDefinition(BerryBushEntry entry, Identifier texture, Map<String, String> names,
            Optional<Supplier<? extends Item>> produce) {
        public BerryBushDefinition(BerryBushEntry entry, Identifier texture, Map<String, String> names) {
            this(entry, texture, names, Optional.empty());
        }
    }

    public record VineDefinition(VineEntry entry, Identifier texture, Map<String, String> names) {
    }

    public record HangingVineDefinition(HangingVineEntry entry, Identifier texture, Map<String, String> names) {
    }

    public record FruitTreeDefinition(FruitTreeEntry entry, Supplier<? extends Block> trunkReference,
            Supplier<? extends LeavesBlock> leavesReference, ResourceKey<Feature> shape,
            Identifier saplingTexture, Identifier overlay, Map<String, String> names, Optional<FruitTreeShape> customShape,
            FruitPlacement placement, Optional<FruitTreeHarvestLootFactory> harvestLoot) {
        public Block trunk() { return trunkReference.get(); }
        public LeavesBlock leaves() { return leavesReference.get(); }
    }

    /** A null item indicates noItem; data generation produces an empty loot table for such blocks. */
    public record BlockDefinition(DeferredBlock<? extends Block> holder, DeferredItem<BlockItem> item,
            Identifier texture, Map<String, String> names, Set<TagKey<Block>> tags, Set<TagKey<Item>> itemTags) {
    }
}
