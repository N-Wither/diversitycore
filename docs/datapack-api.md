# 数据包扩展 Java API

以下公共入口位于 `net.aquiferic.diversitycore.api.datapack`。

- 在服务器线程调用 `DatapackCatalog.entities(server)` 和 `books(server)` 获取当前定义快照，或用 `entity(server, id)`、`book(server, id)` 查询单条。该快照不会随下一次重载改变。调用方需要新数据时重新查询。
- `DatapackCatalog.spawn(level, id, position, reason)` 在已加载且无碰撞的位置生成实体，失败时返回空值。调用方负责授权。用 `logicalEntityId(entity)` 区分共用同一 `EntityType` 的生物。
- `DatapackCatalog.spawnEgg(server, id)` 返回已绑定生物 ID 的新刷怪蛋物品栈。未知 ID 返回空值。创造模式由客户端自动展示，详见[刷怪蛋配置](datapack-examples.md#自动刷怪蛋)。
- `DatapackCatalog.openBook(player, id)` 根据该玩家当前状态发送手册。用 `registerBookCondition` 注册可被条目引用的服务端条件。
- `DatapackCatalog.createBookStack(id)` 创建已绑定逻辑 ID 的通用手册，`bookId(stack)` 读取绑定。内嵌与分文件的 JSON 布局见[手册文档](guidebooks.md)。
- 在 NeoForge 游戏事件总线上订阅 `DatapackCatalog.LifecycleEvent`。其阶段为 `STARTED`、`RELOADED` 和 `STOPPING`。重载事件表示 Neoforge 已完成服务端数据同步入口前的资源交换；若单个定义集合发生校验失败，该集合可能仍是上次有效版本。
- 用 `EntityBehaviorProviders.register` 注册服务端 AI 提供者。任何实例专用的 Goal 或计时状态均应在提供者回调内创建。
- 用 `EntityDefinitionExtensions.register(id, codec)` 注册类型化扩展字段。把对应的命名空间 ID 写进实体 JSON 的 `extensions` 对象，并用返回的 `Key<T>.get(definition)` 获取值。未知字段 ID 或 Codec 错误会导致定义校验失败。
- 用 `GuidebookPageTypes.register` 在客户端和服务器的公共初始化中注册自定义页类型及校验函数，再仅在客户端用 `GuidebookScreen.registerPageRenderer` 注册同 ID 的渲染器。校验函数必须能在资源加载线程和客户端解码阶段工作，适合检查页内字段，无需访问在线玩家或渲染对象。

服务端数据包提供实体行为与手册内容。客户端不需要安装相同数据包，资源包独立提供可视资产。使用自定义 Java 扩展页型的客户端还需要安装对应扩展模组。

## 类型化手册页

在公共初始化中注册页型。下面的示例把页面配置中的 `limit` 解码为整数，把按钮参数解码为经验点数。
服务端守卫检查当前玩家权限和本页配置，随后在服务端授予经验：

```java
import com.mojang.serialization.Codec;
import net.aquiferic.diversitycore.api.datapack.GuidebookPageTypes;
import net.minecraft.commands.Commands;
import net.minecraft.resources.Identifier;

public final class TrainingBookPages {
    public static final GuidebookPageTypes.Type<Integer> TRAINING = GuidebookPageTypes.register(
        Identifier.parse("mymod:training"), Codec.intRange(1, 20).fieldOf("limit").codec());

    public static final GuidebookPageTypes.Action<Integer, Integer> AWARD = TRAINING.registerAction(
        Identifier.parse("mymod:award"), Codec.intRange(1, 20),
        (context, amount) -> context.player().permissions().hasPermission(Commands.LEVEL_GAMEMASTERS)
            && amount <= context.data(),
        (context, amount) -> context.player().giveExperiencePoints(amount));

    private TrainingBookPages() {}

    public static void initialize() {} // 从模组公共初始化调用，触发静态注册。
}
```

手册里的页对象为：

```json
{"type":"mymod:training","data":{"limit":5}}
```

在客户端初始化调用：

```java
import net.aquiferic.diversitycore.client.screen.GuidebookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

GuidebookScreen.registerPageRenderer(TrainingBookPages.TRAINING,
    (limit, graphics, x, y, width, height) ->
        graphics.text(Minecraft.getInstance().font, Component.literal("上限：" + limit), x, y, 0xFF3A2B20, false),
    (limit, controls) -> {
        if (controls.width() >= 80 && controls.height() >= 40) {
            controls.addButton(Component.literal("授予经验"), 0, 20, 80, 20, TrainingBookPages.AWARD, limit);
        }
    });
```

渲染回调收到解码后的页数据。操作按钮坐标相对正文区域。动作只接受已打开会话中的可见条目，
并由服务端重新检查条目解锁、页索引、动作类型和参数。每名玩家一次只有一个交互会话，
有效期为 6000 个服务端 tick。打开新书、成功替换书本定义或退出服务器后，旧会话不能继续操作。
普通只读页面仍使用原有快照。未协商交互通道时按钮显示为禁用。

权限守卫还需核对动作涉及的目标、距离、所有者和物品状态等条件。重复点击允许按固定间隔发起，
一次性奖励须由模组自行持久化领取状态。动作回调可发送反馈，也可调用 `openBook` 获取更新后的快照。
