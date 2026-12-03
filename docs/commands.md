# 指令注册 API

在模组构造期间声明指令，把注册表绑定到 NeoForge 游戏事件总线。参数类型、补全和权限使用 Brigadier 与 Minecraft 原生接口。

```java
import com.mojang.brigadier.arguments.StringArgumentType;
import net.aquiferic.diversitycore.api.command.CommandRegistry;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;

new CommandRegistry()
    .add("greet", () -> Commands.literal("greet")
        .then(Commands.argument("name", StringArgumentType.word())
            .executes(context -> {
                var name = StringArgumentType.getString(context, "name");
                context.getSource().sendSuccess(() -> Component.literal("你好，" + name), false);
                return 1;
            })), "greeting")
    .register(NeoForge.EVENT_BUS);
```

每次创建服务端 dispatcher 都会重新调用工厂。别名继承根节点权限，支持执行根节点及其子命令。单个注册表会拒绝重复名称。若 dispatcher 中已有同名根节点，则保留现有指令。
