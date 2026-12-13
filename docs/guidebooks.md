# 数据包手册

在服务端数据包的 `data/<命名空间>/diversitycore/books/<名称>.json` 定义手册。客户端资源包提供封面、页面图片和语言文件。将 [示例工坊手册数据包](../examples/guidebook) 放入世界的 `datapacks`，重载后即可获得示例手册。

一份定义包含 `schema: 1`、`title`、`icon`、`cover`，可另外配置 `subtitle`、`author`、`accent`（十进制 RGB）和有序的 `chapters`。分类包含独立 ID、标题及条目，条目包含独立 ID、标题和页面。以 `@` 打头的标题或文本用作客户端翻译键。手册一次打开时取得玩家当前可见的服务端快照，修改数据包或获得解锁物品后重新右键打开。

用 `diversitycore:guidebook` 的 `minecraft:custom_data` 组件绑定逻辑 ID：

```mcfunction
give @s diversitycore:guidebook[minecraft:custom_data={book:"diversitycore_example:workshop"}]
```

Java 模组可在物品注册完成后调用
`DatapackCatalog.createBookStack(Identifier.parse("mymod:engineer"))`，把返回的物品用于奖励、容器或创意栏。
需要从已有物品读回 ID 时使用 `DatapackCatalog.bookId(stack)`。物品可先于服务端加载书本定义创建。

## 分文件编写

模组可将以下文件直接放入 `src/main/resources/data/`。第一个文件定义书本，
后两个文件分别定义一个分类和一个条目。目录中的 `engineer` 是该书的路径部分。

`data/mymod/diversitycore/books/engineer.json`

```json
{
  "schema": 1,
  "title": "工程师手册",
  "icon": "minecraft:book",
  "cover": "minecraft:textures/item/book.png",
  "category_files": ["workshop"]
}
```

`data/mymod/diversitycore/book_categories/engineer/workshop.json`

```json
{
  "id": "mymod:workshop",
  "title": "工坊",
  "entry_files": ["machines/furnace"]
}
```

`data/mymod/diversitycore/book_entries/engineer/machines/furnace.json`

```json
{
  "id": "mymod:furnace",
  "title": "熔炉",
  "advancement": "minecraft:story/upgrade_tools",
  "pages": [{"type": "cooking", "reference": "minecraft:glass", "text": "熔炼沙子来制作玻璃。"}]
}
```

引用路径相对于该书的分类或条目目录，省略 `.json` 后缀。可保留内嵌的
`chapters` 和 `entries`；引用文件按列表顺序追加在对应内嵌项之后。
数据包可按原版优先级覆盖单个文件。缺失文件、重复逻辑 ID 和无效 JSON 使用现有的重载回退策略。

条目可用 `advancement` 直接声明原版进度 ID。进度未完成或不存在时，该条目不会发送给该玩家。
`advancement`、`required_item` 和 `condition` 可以组合，玩家须同时满足所有已声明条件。

## 手册主题

在手册根对象中可选地加入以下字段：

```json
{
  "theme": {
    "background": "mymod:textures/gui/guidebook/paper.png",
    "border": "mymod:textures/gui/guidebook/frame.png",
    "navigation_button": "mymod:textures/gui/guidebook/button.png"
  }
}
```

将 PNG 放入客户端资源包或模组 JAR 内的 `assets/mymod/textures/gui/guidebook/`。数据包只填写资源 ID。

| 字段 | 绘制位置 |
|---|---|
| `background` | 拉伸到边框内的整块纸面区域。透明部分显示默认纸面。 |
| `border` | 贴图按整页拉伸，最外侧 4 个 GUI 像素显示边缘。边框内由纸面覆盖。透明边缘显示 `accent` 颜色。 |
| `navigation_button` | 拉伸到目录、条目、翻页、书签和链接按钮。保留原版按钮文字、点击和键盘操作，高亮与禁用状态仍有区别。 |

字段均可省略。缺失的贴图只影响它所在的位置，其余可用贴图仍照常显示。没有主题的旧手册沿用原版界面。客户端资源包重载后，当前打开的书会重新查找贴图。

页面的 `type` 可为 `text`、`image`、`item`、`block`、`recipe`、`cooking` 或 `entity`。需要引用对象的类型通过 `reference` 指定资源 ID。配方由服务端按原版配方展示解析，展示代表性原料和产物。可用 `link` 跳转同一本手册的可见条目。有效的 HTTPS `url` 通过原版确认界面打开。条目可选 `required_item` 或 `condition`，玩家满足全部配置条件时才发送该条目。

配方页按原版配方显示产物数量。实体页引用已注册的实体类型，例如 `minecraft:rabbit`，客户端显示其名称和 3D 预览。作者提供的正文可保持独立翻译键。

使用目录搜索条目标题。条目中的星标保存这一本手册的书签，目录中的星标恢复书签。书签记录在本客户端的游戏目录中。窄窗口会给页面链接单独留一行。缺失的图片和图库纹理显示占位标记。

模组的打开接口、类型化页与交互示例见[数据包扩展 Java API](datapack-api.md)。

`gallery` 页面用 `images` 指定最多 12 张按顺序显示的资源包纹理；缺失图片显示占位。 `contents` 页面列出可见分类，可从该页返回可交互目录。分类和条目 ID 在书内必须唯一。服务端数据包重载后，重新右键手册可取得新快照；已打开的页面继续显示打开时的快照。客户端资源包重载会更新当前页面的图片和实体预览。
