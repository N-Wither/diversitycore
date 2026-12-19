# 用 JSON 注册物品和方块

适用于本分支的 DiversityCore、Minecraft 26.3 和 NeoForge 26.3.0.103。完整例子见[海港内容包](../examples/content-pack)。

## 安装与更新

1. 把目录或 ZIP 放入游戏实例的 `config/diversitycore/packs/`，每个包根目录直接放 `pack.mcmeta`。联机时在服务端和所有客户端安装**同一份**，然后重启两端。无需再复制到世界或客户端资源包目录。
2. 进入创造模式，在 Diversity Core 标签页搜索「潮汐珍珠」。也可以执行 `/give @s harbor:pearl`、`/give @s harbor:seat` 和 `/setblock ~ ~1 ~ harbor:lamp`。潮汐珍珠与玻璃可以无序合成潮汐灯。
3. 新增、删除或改名注册项，修改组件默认值、朝向、碰撞、亮度、自动模型等声明都需要重启。启动时 Core 读取 JSON，再交给 NeoForge 注册物品和方块。普通世界数据包加载时注册表已冻结。
4. 修改标准配方、标签、战利品表后可用 `/reload`。修改客户端独立模型、贴图和语言文件后使用 F3+T。开发期间推荐使用目录，更新 ZIP 前应关服并退出游戏。
5. 注册 ID 会写进存档。删包、调整方块状态或改名之前请先备份世界，并替换受影响的方块和物品。客户端与服务器不自动传输启动内容包。

## 最小例子

在包根目录放入 `pack.mcmeta`。

```json
{"pack":{"description":"Harbor","min_format":[97,1],"max_format":[121,0]}}
```

在 `data/harbor/diversitycore/items/pearl.json` 声明物品。文件路径决定 ID `harbor:pearl`。子目录将保留在 ID 中。

```json
{
  "schema": 1,
  "name": {"text":"潮汐珍珠","color":"#67E8F9"},
  "lore": [{"text":"贝壳里藏着一小片海。","color":"#FFD69B","italic":false}],
  "texture": "minecraft:item/ender_pearl",
  "max_stack_size": 16,
  "glint": true
}
```

在 `data/harbor/diversitycore/blocks/seat.json` 声明可放置的方块。自动注册同 ID 的 BlockItem，不要再创建一份物品声明。

```json
{
  "schema": 1,
  "name": "海港木凳",
  "texture": "minecraft:block/spruce_planks",
  "horizontal_facing": true,
  "sound": "wood",
  "boxes": [[1,0,1,15,8,15],[1,8,13,15,15,15]]
}
```

## 字段

| 通用字段 | 说明 |
| --- | --- |
| `schema`、`name` | 必填。版本为 1，名称可用字符串或原版文本组件。翻译键用 `{"translate":"item.harbor.pearl"}` |
| `texture`、`model` | 必须二选一。纹理模式自动生成模型，自定义模型用 ID，如 `harbor:block/seat` 对应 `assets/harbor/models/block/seat.json` |
| `lore` | 最多 32 行原版文本组件，可用 extra 逐字着色 |
| `max_stack_size` | 1–99，默认 64。有耐久时为 1 |
| `rarity` | common、uncommon、rare 或 epic |
| `fire_resistant`、`glint` | 防火和附魔光效，默认 false |
| `creative_tab`、`visible` | 默认 `diversitycore:example_tab` 和 true。可指定现有分类。隐藏时仍可用命令和配方获取 |
| `components` | 原生数据组件映射，在默认组件绑定阶段解析，优先于同类便捷配置。堆叠、耐久、损伤、名称和物品模型保留给专用字段 |

普通物品可选 `handheld`（使用 texture 时生效）、`durability`（1–1000000）或 `food`。食物包含 nutrition（0–100）、saturation_modifier（0–10，默认 0.6）和 always_edible（默认 false）。耐久只定义容量，消耗时机由具体交互或组件决定。食物与耐久不可同时配置。

| 方块字段 | 说明 |
| --- | --- |
| `hardness`、`resistance` | 硬度和爆炸抗性，默认 1.5 和 6 |
| `light` | 0–15 的整数，默认 0 |
| `sound` | stone、wood、wool、glass、metal、grass、sand、gravel |
| `friction`、`speed_factor`、`jump_factor` | 默认 0.6、1、1 |
| `collision`、`occlusion` | 是否碰撞、遮挡。非整块形状默认关闭遮挡 |
| `boxes` | 1–32 个 [x1,y1,z1,x2,y2,z2]，每轴 0–16，起点严格小于终点。省略时为整方块。texture 模式按盒子生成外观 |
| `horizontal_facing` | 默认 false。启用后正面朝向放置者。基准朝北，模型和碰撞共同旋转 |
| `requires_tool` | 默认 false。启用时配合原版挖掘工具及等级标签 |
| `drops_self` | 默认 true，自动生成掉落自身的战利品表。false 生成空表 |
| `item_model` | 可单独指定手持与背包模型，默认共用方块模型 |

## 资源覆盖与排错

- 物品纹理放在 `assets/harbor/textures/item/`，方块纹理放在 `assets/harbor/textures/block/`。26.3 的方块模型不能使用物品图集。NeoForge OBJ 可用自定义模型 JSON 引用。
- Core 在内存中生成低优先级的 `items`、`models`、`blockstates` 和 `loot_table/blocks` 资源。作者可用标准同路径文件覆盖，原始包不会被修改。
- 每个定义最大 1 MiB。使用自己的小写命名空间，避免与已安装模组冲突。重复 ID、未知顶层字段、反向盒子和不合法的组件会阻止启动。检查 latest.log 中的包名、路径和字段名。注册声明的结构预检入口是 `ContentPacks.validateDefinition`，它不验证资源是否实际存在。
- 执行 `gradlew.bat build runCropRenderVerification`，服务端测试用 ZIP，客户端渲染测试用目录。示例 ZIP 位于 `build/power-bank-gametest/config/diversitycore/packs/harbor.zip`。
