# Machines and recipe viewers

Declare a machine on both physical sides before binding your mod's `ContentRegistry` to the mod event bus.

```java
public static final MachineEntry COMPRESSOR = CONTENT.machines().create("compressor")
    .input("material")
    .output("result")
    .energy(energy -> energy
        .capacity(10_000)
        .maxInput(1_000)
        .maxOutput(0)
        .suppliesEnergy(false))
    .logic(CompressorLogic::new)
    .displayName("Compressor")
    .register();
```

The entry provides deferred handles for the block, item and block-entity type. Core supplies the menu, save/load for inventory and energy, capability registration, and datagen metadata. Slot IDs are stored in saves, so keep them stable. The standard menu supports up to 21 slots. The input filter is used on both sides. An optional automation-side predicate receives directions relative to the machine when its front faces north, or `null` for an unsided query. Item automation inserts into input slots and extracts from output slots.

Each block entity creates its own `MachineLogic`. Its server-side `MachineContext` lets you read the inventory and effective stats, then update slots and energy together within a NeoForge transaction. Save operation-specific state with the logic's `save` and `load` hooks. Call `machine.markChanged()` after changing persistent logic state independently of a committed slot or energy change.

## Redstone control

Opt in with `.redstoneControl(MyBlocks::compressorIcon)`. The method supplies the main tab icon, for example by returning `COMPRESSOR.item().get().getDefaultInstance()`. The redstone dust tab displays the current enabled state and offers Disabled, High Signal (7–15), and Low Signal (0–6). The machine uses the strongest neighboring signal. New machines and saves without a stored mode default to Low Signal.

Core saves the selected mode per machine. When disabled, the machine pauses processing and preserves its progress. Configured input and output, including automatic energy pushing, continue to operate. Read the effective state on the server with `MachineContextView.isEnabled()`.

## Effective values

Use `.stat(id, base)` for additional stats such as FE per operation. Use `.modifiers((machine, values) -> ...)` to read live settings or apply modifiers based on the machine's inventory. Values are resolved on the server with the last override taking priority, followed by the sum of additions and product of multipliers. Results are rounded and clamped to the supported range. Both energy rates are shared per-machine limits in FE/t. The energy direction switches determine whether external transfers are permitted. A capacity reduction retains stored energy and blocks further insertion until space is available.

## Recipes and viewers

Declare native recipes with `RECIPES.registerType("compressing", serializerSupplier, true)` and bind the registry with `RECIPES.register(bus)`. The returned type and serializer handles use your mod namespace. Supply both the datapack map codec and network codec in the serializer when enabling native recipe synchronization. The third argument opts in to NeoForge's native recipe sync.

Use `RecipeViewerRegistry.registerNative(category, type, mapper)` to display those recipes. For entries generated from live server data, use `RecipeViewerRegistry.register(category, serverLevel -> displays)`. Each category supplies a translated title and station item. Each entry supplies a stable ID, up to eight item slots with roles, and up to six lines of text. Prefix virtual entry paths with `/` to distinguish them from native recipe IDs in JEI. Core synchronizes display snapshots on login and datapack reload independently of native recipe synchronization.

The built-in fuel generator uses the same fuel resolver for its 20 FE/t logic and JEI fuel entries. Context-dependent fuel entries use a reference generator at the overworld spawn. Installed machines resolve fuel with their own coordinates and stack. The generator pauses when the next full tick of energy will exceed its buffer capacity.

## Verification

Run `check` for server GameTests. Run `runMachineClientVerification` for the integrated-server and client checks. Add `-PwithJei` to run that client check with the optional JEI integration.

## Custom blocks and tanks

Use `.block(CustomMachineBlock::new)` to specialize placement, shapes, or interaction while keeping Core's block entity and ticker. The subclass constructor receives the block properties and machine entry supplier.

Declare a tank with `.tank("water", 4000)`. Tank names are stable save keys, and capacity is in millibuckets. `MachineContext.tank("water")` returns a one-index NeoForge fluid handler. Use index 0 and include transfers in the same transaction as other machine changes. For player interaction or automation, expose that handler from the machine's own block or menu. Use a custom menu to render tanks.
