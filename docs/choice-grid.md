# ChoiceGrid

DiversityCore 0.3.6 provides `ChoiceGrid<T>` in `net.aquiferic.diversitycore.client.screen.widgets`. Use it in client screens to choose one value from a grid of 16 × 16 icons. Keep the widget and its imports in client code.

## Add a grid to a container screen

This example uses a string as the selection and shows one row at a time. Replace the assignment in the confirmation callback with your menu action for server-owned state. Supply the synchronized value through the selection getter.

```java
import java.util.List;
import net.aquiferic.diversitycore.client.screen.widgets.ChoiceGrid;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.item.Items;

// Inside an AbstractContainerScreen subclass
private ChoiceGrid<String> materials;
private String selected = "iron";

@Override protected void init() {
    super.init();
    var entries = List.of(
        ChoiceGrid.Entry.item("iron", Items.IRON_INGOT.getDefaultInstance()),
        ChoiceGrid.Entry.item("copper", Items.COPPER_INGOT.getDefaultInstance()),
        ChoiceGrid.Entry.item("gold", Items.GOLD_INGOT.getDefaultInstance())
    );
    materials = addRenderableWidget(new ChoiceGrid<>(leftPos - 56, topPos, 56, 2, 1,
        entries, () -> selected, value -> selected = value));
}

@Override public boolean keyPressed(KeyEvent event) {
    return materials.startNavigation(this, event) || super.keyPressed(event);
}

@Override public boolean mouseScrolled(double x, double y, double sx, double sy) {
    return materials.mouseScrolled(x, y, sx, sy) || super.mouseScrolled(x, y, sx, sy);
}
```

The first five arguments are x, y, width, column count and maximum visible rows. Reserve at least 16 pixels per column plus 12 pixels when scrolling is possible, or 4 when all rows fit. The grid computes its height and collapses when empty. For a panel outside the inventory, include its bounds in your screen’s outside-click and recipe viewer exclusion checks.

## Selection and controls

- Give each entry a unique non-null value. The selection getter may return `null`. Clicking an icon or pressing Enter or Space invokes the callback with the original value.
- Arrow keys move focus one cell at a time. Moving past a vertical page edge reveals the adjacent page. Page Up and Page Down move by a page. The wheel moves one row and the scrollbar supports dragging.
- `startNavigation` lets the first arrow start from the selected value when no other widget has focus. If a screen has several grids, forward this shortcut only to the default one.
- `materials.filter(value -> !value.equals("gold"), true)` hides gold. Pass `false` as the second argument to disable interaction. Filtering clears focus if it hides the focused entry. Use `materials.filter(value -> true, true)` to restore all entries.

## Custom rendering

`Entry.item` takes its label from the stack. Create item stacks after joining a world. For a title screen or custom sprite, provide an explicit label and drawing callback, for example `new ChoiceGrid.Entry<>("blue", Component.literal("Blue"), (g, x, y) -> g.fill(x, y, x + 16, y + 16, 0xFF5278B8))`.

The default skin uses DiversityCore's widgets atlas. To use another theme, pass a `ChoiceGrid.Skin` as the last constructor argument. Override any of `panel`, `button`, `focus` and `scrollbar`. All positions use absolute GUI coordinates. Skin callbacks draw the control while the grid retains focus, hit testing and input handling.
