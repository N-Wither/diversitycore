package net.aquiferic.diversitycore.api.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** 在模组构造期间声明命令。每次创建服务端 dispatcher 时都会重新构建节点。 */
public final class CommandRegistry {
    private final Map<String, Definition> commands = new LinkedHashMap<>();
    private final java.util.Set<String> names = new java.util.HashSet<>();
    private boolean attached;

    public CommandRegistry add(String name, Supplier<LiteralArgumentBuilder<CommandSourceStack>> factory,
                               String... aliases) {
        if (attached) throw new IllegalStateException("Command registry already attached");
        java.util.Objects.requireNonNull(factory);
        var all = new java.util.HashSet<String>();
        all.add(name);
        for (String alias : aliases) {
            if (!all.add(alias)) throw new IllegalArgumentException("Duplicate command: " + alias);
        }
        for (String literal : all) {
            if (!literal.matches("[a-z0-9_:-]+") || names.contains(literal)) {
                throw new IllegalArgumentException("Invalid or duplicate command: " + literal);
            }
        }
        names.addAll(all);
        commands.put(name, new Definition(factory, java.util.List.of(aliases)));
        return this;
    }

    /** 传入 NeoForge 游戏事件总线。 */
    public void register(IEventBus gameBus) {
        if (attached) throw new IllegalStateException("Command registry already attached");
        attached = true;
        gameBus.addListener(this::registerCommands);
    }

    private void registerCommands(RegisterCommandsEvent event) {
        var dispatcher = event.getDispatcher();
        commands.forEach((name, definition) -> {
            if (dispatcher.getRoot().getChild(name) != null) return;
            var builder = definition.factory().get();
            if (!builder.getLiteral().equals(name)) throw new IllegalArgumentException("Expected " + name);
            var node = dispatcher.register(builder);
            for (String alias : definition.aliases()) {
                if (dispatcher.getRoot().getChild(alias) != null) continue;
                var redirect = Commands.literal(alias).requires(node.getRequirement()).redirect(node);
                if (node.getCommand() != null) redirect.executes(node.getCommand());
                dispatcher.register(redirect);
            }
        });
    }

    private record Definition(Supplier<LiteralArgumentBuilder<CommandSourceStack>> factory,
                              java.util.List<String> aliases) {}
}
