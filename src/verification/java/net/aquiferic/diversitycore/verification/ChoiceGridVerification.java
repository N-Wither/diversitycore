package net.aquiferic.diversitycore.verification;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import net.aquiferic.diversitycore.client.screen.widgets.ChoiceGrid;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

final class ChoiceGridVerification {
    static void verify() {
        var confirmed = new ArrayList<String>();
        // Title-screen fixture: item components are bound only after joining a world.
        var entries = java.util.List.of("first", "second", "third").stream()
            .map(value -> new ChoiceGrid.Entry<>(value, Component.literal(value),
                (g, x, y) -> g.fill(x, y, x + 16, y + 16, 0xFFAC742F))).toList();
        var choices = new ChoiceGrid<>(0, 0, 60, 2, 1, entries, () -> "first", confirmed::add);
        checkMove(choices, 0, InputConstants.KEY_DOWN, 2);
        choices.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 13, 0));
        choices.filter(value -> !value.equals("third"), true);
        if (choices.getFocused() != null || choices.children().size() != 2) throw new AssertionError("Stale focus");
        checkMove(choices, 0, InputConstants.KEY_RIGHT, 1);
        choices.keyPressed(new KeyEvent(InputConstants.KEY_SPACE, 32, 0));
        choices.setPosition(100, 50);
        var click = new MouseButtonEvent(115, 60, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        if (!choices.mouseClicked(click, false)) throw new AssertionError("Moved grid did not receive click");
        choices.mouseReleased(click);
        choices.filter(value -> true, false);
        if (choices.mouseClicked(click, false)) throw new AssertionError("Disabled grid accepted click");
        choices.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 13, 0));
        choices.filter(value -> false, true);
        if (choices.getHeight() != 0 || choices.visible || !confirmed.equals(java.util.List.of("third", "second", "first")))
            throw new AssertionError("Filtered or disabled grid confirmed wrong value " + confirmed);
        System.out.println("CHOICE_GRID_PASSED");
    }

    private static void checkMove(ChoiceGrid<?> grid, int from, int key, int to) {
        grid.setFocused(grid.children().get(from));
        if (!grid.keyPressed(new KeyEvent(key, key | (1 << 30), 0)) || grid.getFocused() != grid.children().get(to)
                || !grid.children().get(to).isActive()) throw new AssertionError("Cannot navigate " + from + " -> " + to);
    }
}
