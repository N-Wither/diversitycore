# 数据包手册

在服务端数据包的 `data/<命名空间>/diversitycore/books/<名称>.json` 定义手册。客户端资源包提供封面、页面图片和语言文件。将 [示例工坊手册数据包](../examples/guidebook) 放入世界的 `datapacks`，重载后即可获得示例手册。

一份定义包含 `schema: 1`、`title`、`icon`、`cover`，可另外配置 `subtitle`、`author`、`accent`（十进制 RGB）和有序的 `chapters`。分类包含独立 ID、标题及条目，条目包含独立 ID、标题和页面。以 `@` 打头的标题或文本用作客户端翻译键。手册一次打开时取得玩家当前可见的服务端快照，修改数据包或获得解锁物品后重新右键打开。

用 `diversitycore:guidebook` 的 `minecraft:custom_data` 组件绑定逻辑 ID：

```mcfunction
give @s diversitycore:guidebook[minecraft:custom_data={book:"diversitycore_example:workshop"}]
```

同一数据包还提供《原版武器手册》。它用分文件目录介绍钻石剑、钻石斧和弓的性能与用途，
每个条目还附有原版合成页。要启用插画主题，请将 [演示资源包](../examples/guidebook/weapons-resource-pack) 单独复制到客户端的 `resourcepacks` 目录并启用。未启用时，手册仍可使用，界面回退到基础纸面与按钮。装入数据包并重载后，执行下列命令并持书右键：

```mcfunction
give @s diversitycore:guidebook[minecraft:custom_data={book:"diversitycore_example:weapons"}]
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
    "navigation_button": "mymod:textures/gui/guidebook/button.png",
    "navigation_hover": "mymod:textures/gui/guidebook/button_highlight.png",
    "navigation_disabled": "mymod:textures/gui/guidebook/button_disabled.png",
    "paper_color": "#f3ebd8",
    "text_color": "#3c3227",
    "heading_color": "#234640"
  }
}
```

将 PNG 放入客户端资源包或模组 JAR 内的 `assets/mymod/textures/gui/guidebook/`。数据包只填写资源 ID。

| 字段 | 绘制位置 |
|---|---|
| `background` | 拉伸到边框内的整块纸面区域。透明部分显示默认纸面。 |
| `border` | 贴图按整页拉伸，最外侧 4 个 GUI 像素显示边缘。边框内由纸面覆盖。透明边缘显示 `accent` 颜色。 |
| `navigation_button` | 拉伸到目录、条目、翻页、书签和链接按钮。保留原版按钮文字、点击和键盘操作，高亮与禁用状态仍有区别。 |
| `navigation_hover` | 鼠标悬停或键盘聚焦时使用。省略或缺失时，对普通按钮贴图加高亮。 |
| `navigation_disabled` | 按钮禁用时使用。省略或缺失时，将普通按钮贴图压暗。 |
| `paper_color`、`text_color`、`heading_color` | 用 `#RRGGBB` 指定纸面底色、正文和标题颜色。省略标题色时使用正文色。 |

字段均可省略。缺失的贴图只影响它所在的位置，其余可用贴图仍照常显示。没有主题的旧手册沿用原版界面。客户端资源包重载后，当前打开的书会重新查找贴图。

## 自定义布局

在书本根对象中加入 `layout`。可只写需要调整的字段，省略的区域继续使用原来的位置。
下面把搜索框和目录收窄，将正文放在内框中部，并把关闭按钮移到页脚最右侧。

```json
{
  "layout": {
    "width": 420,
    "height": 270,
    "row_height": 21,
    "row_gap": 4,
    "regions": {
      "search": {"x": 8, "y": 20, "width": 84, "height": 8},
      "list": {"x": 8, "y": 30, "width": 84, "height": 49},
      "body": {"x": 8, "y": 19, "width": 84, "height": 60},
      "close": {"x": 90, "y": 87, "width": 8, "height": 9}
    }
  }
}
```

- `width` 和 `height` 是面板的最大尺寸，单位为 GUI 像素。范围分别为 260–720 和 180–480。窗口较小时，面板会缩到可用空间。
- `row_height` 和 `row_gap` 是目录与条目列表的行高和间距，单位为 GUI 像素。范围分别为 16–40 和 0–16，默认分别是 19 和 3。
- 区域的 `x`、`y`、`width`、`height` 用内框百分比表示，从左上角开始。宽和高应大于零，矩形须完整落在 0–100 的范围内。窗口太小时，装不下控件的自定义区域会回退到默认位置。
- 同一屏幕上的区域应留出互不遮挡的空间。书签、返回和关闭仍使用原来的操作语义。Java 扩展页的 `PageControls` 坐标相对于实际正文区域。

| 区域 | 用途 |
|---|---|
| `heading`、`subtitle`、`icon`、`cover` | 标题、副标题与作者、物品图标、封面贴图。 |
| `search`、`list`、`body` | 搜索框、分类与条目列表、可滚动的正文裁剪区。 |
| `back`、`forward`、`home`、`bookmark`、`close` | 历史、首页、书签和关闭按钮。 |
| `previous_page`、`next_page` | 列表与条目页的翻页按钮。 |
| `contents_link`、`internal_link`、`external_link` | 目录页入口、书内链接和外部链接按钮。 |

示例包还附带一份 [测绘员手记](../examples/guidebook/data/diversitycore_example/diversitycore/books/surveyor.json)。
安装同一个示例数据包后，使用下面的命令打开。颜色和布局都在一份 JSON 里，可以直接改来试用。

```mcfunction
give @s diversitycore:guidebook[minecraft:custom_data={book:"diversitycore_example:surveyor"}]
```

页面的 `type` 可为 `text`、`image`、`item`、`block`、`recipe`、`cooking` 或 `entity`。需要引用对象的类型通过 `reference` 指定资源 ID。配方由服务端按原版配方展示解析，展示代表性原料和产物。可用 `link` 跳转同一本手册的可见条目。有效的 HTTPS `url` 通过原版确认界面打开。条目可选 `required_item` 或 `condition`，玩家满足全部配置条件时才发送该条目。

配方页按原版配方显示产物数量。实体页引用已注册的实体类型，例如 `minecraft:rabbit`，客户端显示其名称和 3D 预览。作者提供的正文可保持独立翻译键。

使用目录搜索条目标题。条目中的星标保存这一本手册的书签，目录中的星标恢复书签。书签记录在本客户端的游戏目录中。窄窗口会给页面链接单独留一行。缺失的图片和图库纹理显示占位标记。

模组的打开接口、类型化页与交互示例见[数据包扩展 Java API](datapack-api.md)。

`gallery` 页面用 `images` 指定最多 12 张按顺序显示的资源包纹理；缺失图片显示占位。 `contents` 页面列出可见分类，可从该页返回可交互目录。分类和条目 ID 在书内必须唯一。服务端数据包重载后，重新右键手册可取得新快照；已打开的页面继续显示打开时的快照。客户端资源包重载会更新当前页面的图片和实体预览。
