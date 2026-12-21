# 数据包手册

## Core 内置手册

在 Diversity Core 创造栏中取出手册，或执行 `/give @s diversitycore:manual`。右键即可打开。
书籍和专用物品共用 ID `diversitycore:manual`。它自带「Diversity Core」分类 `diversitycore:basics`，
物品不需要附加组件。其他书籍仍可使用下文的通用物品。

将 [菜园笔记](../examples/manual/field_notes) 和 [厨房食谱](../examples/manual/pantry) 两个目录分别放进世界的
`datapacks`，执行 `/reload` 后重新打开手册。进入「菜园笔记」会看到绿色纸面，打开「兔肉煲」会切换为暖色、
居中加粗的版面。点击 ↗ 跳回「胡萝卜」即可看到分类原本的样式，点击 ‹ 回到食谱。
厨房食谱依赖菜园笔记提供的分类。示例随仓库提供，不会默认装入游戏。

## 双栏阅读器

内置手册使用双栏布局。其他书籍在书籍根对象写入以下配置即可启用。省略 `sidebar` 的书籍保持原来的翻页目录和区域布局。

```json
{
  "layout": {"sidebar": true, "width": 520, "height": 340, "row_height": 18, "row_gap": 2}
}
```

左侧搜索分类标题、分类的可选短标题 `sidebar_title` 和条目标题。点击分类可展开并打开第一条或收起该组。
侧栏和正文分别滚动，条目图标取自物品、方块、配方结果或正文中的物品元素。
首页打开第一条可见条目。点击 ☆ 收藏当前条目，再点 ★ 取消收藏。展开侧栏顶部的「已收藏」可浏览本书所有当前可读的收藏条目，点击条目会使用原分类样式。
右上角显示页码，工具栏提供历史、首页、书签、链接、翻页和关闭按钮。

双栏模式使用书籍根布局固定外框和目录尺寸，切换条目时保留目录位置。
不同扩展可以分别调整右侧正文的内边距、行高、颜色、贴图和元素样式。下文的 `layout.regions` 用于传统版式。
完整示例见 [内置手册](../src/main/resources/data/diversitycore/diversitycore/books/manual.json) 与
[样式表](../src/main/resources/data/diversitycore/diversitycore/book_styles/manual.json)。

## 续读、流式正文和分页

右键打开实体手册后，服务器将当前可见条目的 ID 写入这本物品的 `diversitycore:last_read_entry` 数据组件。
同一书籍的两本物品可以记住不同的条目。下次持书打开时，从上次条目的开头继续阅读。已移除或当前未解锁的条目不会恢复。
这个记录不保存滚动距离和页码。收藏独立保存在客户端，按书籍 ID 共享，兼容原来的单个书签。直接调用 `DatapackCatalog.openBook` 不会改动物品。

条目的 `pages` 表示有序内容段。相邻内容段默认在同一个可滚动页面中连续显示。需要翻页的位置插入
`{"type":"page_break"}`，既可以插在 `pages` 里，也可以插在一段的 `elements` 里。开头、结尾及连续的分页符不会额外产生空白页。
翻页按钮和页码按实际分页计算。Java 页动作仍以原始 `pages` 下标校验，分页符本身也占用数组位置。
下面的条目实际显示两页，第一页包含说明和配方，第二页包含一条提示。

```json
{
  "id": "workshop:repair",
  "title": "维修工具",
  "pages": [
    {"type": "text", "text": "准备铁粒、皮革和铁锭。"},
    {"type": "recipe_view", "reference": "diversitycore:wrench"},
    {"type": "page_break"},
    {"elements": [{"type": "note", "text": "对着支持旋转的方块使用扳手。"}]}
  ]
}
```

## 分类主页和链接

把主页放在分类的 `entries` 首位，展开分类时会自动打开。Core 和 FarmLife Crops 的主页复用各自的 `banner.png`。

在 `elements` 中加入 `link`。目标在 `reference` 和 `url` 中二选一。省略 `text` 时显示条目标题或网址。不可见条目及无效网址的按钮会禁用，外链仅接受 HTTPS 并通过游戏确认窗口打开。

```json
{"elements":[
  {"type":"link","reference":"diversitycore:wrench"},
  {"type":"link","url":"https://github.com/n-wither/diversitycore","text":"项目主页"}
]}
```

## 图片元素

在 `elements` 或 `pages` 中使用完整资源 ID，包含命名空间、路径和扩展名。下例读取客户端的 `assets/diversitycore/textures/item/manual.png`。支持 Minecraft 可解码的 PNG，图片资源来自模组或客户端资源包。

```json
{"type":"image","reference":"diversitycore:textures/item/manual.png"}
```

## GuidebookStructure 结构预览

在页面的 `elements` 中加入以下元素。第一层为底座，第二层为朝北的熔炉。

```json
{
  "type": "structure",
  "structure": {
    "layers": [
      ["BBB", "BBB", "BBB"],
      [".F.", "...", "..."]
    ],
    "palette": {
      "B": "minecraft:bricks",
      "F": "minecraft:furnace[facing=north]"
    }
  }
}
```

`layers` 从下往上排列，每层从北向南逐行书写，每行从西向东。所有层的长宽必须一致。句点和空格表示留空，其余字符在 `palette` 中对应方块状态，未指定的属性使用默认值。

也可以直接引用数据包中的 `data/example/structure/workshop/kiln.nbt`。

```json
{"type":"structure","structure":{"nbt":"example:workshop/kiln"}}
```

服务端重载手册时读取原版结构文件，支持 gzip 或未压缩 NBT，读取预算为 2 MiB。多套调色板只取第一套。客户端只接收解析后的方块布局，不渲染实体或方块实体数据。每轴最多 32 格，总体积最多 4096 格，调色板最多 128 项。

左右箭头每次旋转 90°。用 − 和 + 循环查看各层，点击层号回到全貌。下方图标统计当前视图中有对应物品的方块。可用元素样式 `height` 调整预览高度，默认为 138，范围为 48 至 320。

## RecipeView 配方组件

在 `pages` 或 `elements` 内写入 `recipe_view` 并指定配方的资源 ID。使用配方 ID，不要填写产物 ID。
旧的 `recipe` 和 `cooking` 也使用相同的展示逻辑。以下是一段包含标题和两个配方的内容。

```json
{
  "elements": [
    {"type": "heading", "text": "加工示例"},
    {"type": "recipe_view", "reference": "minecraft:glass"},
    {"type": "recipe_view", "reference": "kitchenkit:cooking/beetroot_soup", "style": {"text-align": "center"}}
  ]
}
```

服务端优先解析原版的有序与无序合成、炉类、切石和锻造展示，显示代表性输入、工作站、产物数量和可用的加工时间。
该路径不需要配方查看器。原版展示只取每个槽位的代表物品，不循环标签内全部候选物品。
没有可用原版展示时，客户端会依次查询已注册的配方查看器。Core 内置 JEI 适配，按公开配方 ID 或来源 ID 获取
JEI 的实际布局。其他查看器可以通过客户端 `RecipeView.register(viewerId, provider)` 和 `unregister(viewerId)` 接入。
缺少配方、查看器没有公开该配方或布局创建失败时，正文原位显示带配方 ID 的错误信息，后续内容仍可阅读。

## 用 class 和 id 排版页面

在条目的 `pages` 数组中增加一个页面对象。以下示例可以直接作为完整条目使用。

```json
{
  "id": "workshop:tools",
  "title": "维修工具",
  "style": {
    "rules": {
      "heading": {"color": "#285340"},
      ".tip": {"padding": 6, "background-color": "#e7efe5"},
      ".compact": {"padding": 4},
      "#rotate": {"border-width": 1, "border-color": "#769482"}
    }
  },
  "pages": [{
    "elements": [
      {"type": "heading", "text": "调整朝向"},
      {"type": "item", "reference": "diversitycore:wrench"},
      {"type": "divider", "style": {"width": "75%"}},
      {"type": "note", "class": "tip compact", "id": "rotate", "text": "手持扳手右键点击可旋转方块。", "style": {"margin-top": "6px"}}
    ]
  }]
}
```

`elements` 按顺序从上往下排列，每个 `pages` 内容段最多 64 个。普通内置页可以在已有展示和说明之后追加元素。
自定义 Java 渲染器接管整页时自行处理页面内容。正文支持翻译键。

| 元素类型 | 内容 |
|---|---|
| `heading`、`text`、`note` | 使用 `text` 写标题、段落或提示。标题默认粗体，提示默认有底色。 |
| `item` | `reference` 指定物品，默认显示本地化名称，可用 `text` 覆盖。 |
| `image` | `reference` 指定客户端纹理，按原比例适配可用宽度，`height` 指定最大高度，默认 64。可附加文字。 |
| `divider`、`spacer` | 分隔线和空白。默认高度分别为 1 和 8 个 GUI 像素。 |

将 `rules` 放进样式表根对象、`style` 或 `layout`。上下层相同选择器按属性合并，最多 128 条规则。
同一元素先应用 `*`，再应用类型、各个 `.class`、`#id`，最后应用元素行内 `style`。
多个类以空格隔开，按 `class` 中从左到右的顺序覆盖。ID 在同一个页面的显式元素内唯一。
名称以英文字母或下划线开头，可含数字和连字符，最长 64 个字符。使用简单选择器，不支持组合选择器和伪类。

- 盒子支持 `width`、`height`、`padding`、`margin-top`、`margin-bottom`、`border-width`、`border-color`、`background-color`。宽度支持 1%–100%，其他尺寸使用非负整数或整数字符串加 `px`。内容会自动撑开高度，边框最多 4 像素。
- 文字支持 `color`、`text-align`、`font-weight`、`font-style`、`line-height`。颜色使用 `#RRGGBB`，其余值见下文样式表。文字自动换行。
- 双栏阅读器也提供预置选择器。下表列出各控件实际采用的属性，避免误把控件当成自由排版的正文。

| 选择器 | 可调整的内容 |
|---|---|
| `#sidebar`、`#search` | 书籍级侧栏和搜索框的底色、边框色。侧栏还可设宽度，搜索框可设字色。 |
| `.category`、`.entry`、`.selected` | 分类、条目、选中条目的底色、边框色和字色。 |
| `#title`、`#toolbar` | 高度、底色和分隔线颜色。标题还支持字色、粗细和对齐。 |
| `.control` | 工具栏按钮的底色、边框色和字色。可用 `#back`、`#forward`、`#home`、`#bookmark`、`#link`、`#external`、`#previous`、`#next` 和 `#close` 分别设置。 |
| `#body` | 正文区域底色和内边距。 |
| `#illustration`、`#description` | 内置物品预览和普通描述，分别带有 `.preview` 和 `.prose` 类，采用正文元素样式。 |

## 多个数据包扩展同一本书

每个扩展使用独立文件 `data/<命名空间>/diversitycore/book_extensions/<扩展路径>.json`。
以下文件放在 `data/orchard/diversitycore/book_extensions/fruit.json`，为内置手册新增一个分类。

```json
{
  "schema": 1,
  "book": "diversitycore:manual",
  "priority": 100,
  "style": {"background-color": "#f2efd8", "color": "#343e26", "width": "410px"},
  "chapters": [
    {
      "id": "orchard:fruit",
      "title": "果园",
      "entries": [
        {"id": "orchard:apple", "title": "苹果", "pages": [{"type": "item", "reference": "minecraft:apple"}]}
      ]
    }
  ]
}
```

另一个包可以在 `data/kitchen/diversitycore/book_extensions/apple.json` 给果园追加条目。

```json
{
  "schema": 1,
  "book": "diversitycore:manual",
  "category": "orchard:fruit",
  "style": {"color": "#822c24", "text-align": "center", "line-height": 14},
  "entries": [
    {
      "id": "kitchen:golden_apple",
      "title": "金苹果",
      "style": {"font-weight": "bold"},
      "pages": [{"type": "recipe", "reference": "minecraft:golden_apple", "text": "用金锭围住苹果。"}]
    }
  ]
}
```

- 每个扩展选择一种形式。用 `chapters` 或 `category_files` 新建分类，或用 `category` 指定目标分类并通过 `entries` 或 `entry_files` 追加条目。仅追加到内置分类时填写 `"category": "diversitycore:basics"`。
- 分文件路径从扩展所属命名空间读取。目标为 `diversitycore:manual` 时，`kitchen` 包的 `"entry_files": ["fruit/apple"]` 指向 `data/kitchen/diversitycore/book_entries/manual/fruit/apple.json`。分类文件同理，目录改为 `book_categories`。引用文件跟在内嵌内容之后。
- 基础书籍先加载，再按新建分类、追加条目两个阶段处理扩展。每阶段按整数 `priority` 升序，默认 0，同值按完整扩展 ID 字典序排列。分类自带条目排在后续追加条目前。
- 同一路径的资源由高优先级数据包覆盖。希望并存时请使用不同的扩展 ID。书内分类 ID、条目 ID 分别唯一，先加载的保留，重复项会记录警告并跳过。重复分类下的内容也会跳过。
- 目标书籍不存在时忽略扩展。分类不存在、引用缺失、样式无效或超限时记录警告并跳过该扩展。每本书最多 32 个分类，每个分类最多 64 个条目，每条最多 32 个 `pages` 内容段。扩展合并后的编码及实际发送的玩家快照各限 262144 个字符，配方解析也可能增大快照。
- 移除扩展或修改文件后重载，再重新打开手册。解锁条件仍在服务端检查，隐藏条目及其独立样式不会发送给客户端。

## 样式表与继承

书籍、扩展、分类、条目都支持 `stylesheet` 和 `style`。例如 `"stylesheet": "field_notes:leaf"`
会加载 [leaf.json](../examples/manual/field_notes/data/field_notes/diversitycore/book_styles/leaf.json)。
路径为 `data/<命名空间>/diversitycore/book_styles/<名称>.json`。文件根对象和 `style` 使用同一组 JSON 属性，
借用了 CSS 的属性名，不解析 CSS 文件、选择器或表达式。

每层先继承上层的值，再应用样式表、这一层的 `theme`、`layout`、`accent`，最后应用行内 `style`。
扩展的样式只作用于它贡献的内容。向已有分类追加条目时，继承顺序为目标分类 → 追加扩展 → 条目。
区域按区域名分别覆盖，矩形必须完整填写。传统版式的首页和搜索结果沿用书籍样式，分类列表页使用分类样式，打开条目后该条目的所有页共用其样式。

| 属性 | 可用值和作用 |
|---|---|
| `background-color`、`color`、`heading-color`、`border-color` | 纸面、正文、标题、边框底色，使用 `#RRGGBB`。 |
| `background-image`、`border-image` | 客户端贴图 ID。使用 `"none"` 清除继承的贴图。 |
| `navigation-button`、`navigation-hover`、`navigation-disabled` | 三种按钮状态的贴图 ID，也支持 `"none"`。 |
| `width`、`height` | 面板最大宽度 260–720、高度 180–480。 |
| `row-height`、`row-gap` | 列表行高 16–40、间距 0–16。 |
| `regions` | 使用下文的百分比布局。可用 `{"body":"auto"}` 恢复某一区域的默认布局。 |
| `padding` | 正文左右内边距 0–32，默认 6。窄区域会自动缩小，给配方留出空间。 |
| `line-height`、`text-align` | 正文行高 9–32，默认 11。对齐取 `left`、`center`、`right`。 |
| `font-weight`、`font-style`、`text-shadow` | 正文粗细取 `normal` 或 `bold`，字形取 `normal` 或 `italic`，阴影使用布尔值。 |

尺寸和间距可用整数或带 `px` 的整数字符串，单位为 GUI 像素。内置页面的文字排版作用于描述正文，
Java 自定义页自行绘制文字，渲染器和按钮使用扣除左右内边距后的同一宽度。

## 定义独立书籍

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

页面的 `type` 可为 `text`、`image`、`item`、`block`、`recipe_view`、`recipe`、`cooking`、`page_break` 或 `entity`。需要引用对象的类型通过 `reference` 指定资源 ID。配方展示和查看器兼容性见上文 RecipeView。可用 `link` 跳转同一本手册的可见条目。有效的 HTTPS `url` 通过原版确认界面打开。条目可选 `required_item` 或 `condition`，玩家满足全部配置条件时才发送该条目。

配方页按原版配方显示产物数量。实体页引用已注册的实体类型，例如 `minecraft:rabbit`，客户端显示其名称和 3D 预览。作者提供的正文可保持独立翻译键。

使用目录搜索条目标题。传统版式的目录星标会打开最近收藏且仍可见的条目。收藏保存在客户端游戏目录中的 `diversitycore-guidebook-bookmarks.properties`。窄窗口会给页面链接单独留一行。图片不存在、格式不支持或 PNG 损坏时，原位显示带资源 ID 的红色错误信息。

模组的打开接口、类型化页与交互示例见[数据包扩展 Java API](datapack-api.md)。

`gallery` 页面用 `images` 指定最多 12 张按顺序显示的资源包纹理。 `contents` 页面列出可见分类，可从该页返回可交互目录。分类和条目 ID 在书内必须唯一。服务端数据包重载后，重新右键手册可取得新快照；已打开的页面继续显示打开时的快照。客户端资源包重载会更新当前页面的图片和实体预览。
