package net.aquiferic.diversitycore.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Set;
import java.util.TreeSet;
import net.aquiferic.diversitycore.api.command.CommandRegistry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.neoforged.bus.api.IEventBus;

public final class ModCommands {
    private ModCommands() {}

    public static void register(IEventBus gameBus) {
        new CommandRegistry()
            .add("divr", () -> Commands.literal("divr")
                .then(net.aquiferic.diversitycore.datapack.DatapackEntities.entityCommand())
                .then(Commands.literal("wsit").executes(context -> showStructures(context.getSource()))))
            .register(gameBus);
    }

    private static int showStructures(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = player.level();
        var pos = player.blockPosition();
        var section = SectionPos.of(pos);
        var manager = level.structureManager();
        var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        Set<String> ids = new TreeSet<>();
        for (var start : manager.startsForStructure(section.x(), section.z(), structure -> true)) {
            if (manager.structureHasPieceAt(pos, start)) {
                registry.getResourceKey(start.getStructure()).ifPresent(key -> ids.add(key.identifier().toString()));
            }
        }

        if (ids.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("commands.diversitycore.wsit.none"), false);
        } else {
            source.sendSuccess(() -> Component.translatable("commands.diversitycore.wsit.found",
                ComponentUtils.formatList(ids, Component::literal)), false);
        }
        return ids.size();
    }
}
