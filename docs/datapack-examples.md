# 示例数据包与资源包

适用于 Minecraft 26.3 和对应 NeoForge 的 DiversityCore 构建。

## 内置演示 · 雷脊龙

雷脊龙内置于模组。默认使用原版暗海晶石纹理和普通蛋模型。要使用下图的龙身和专属刷怪蛋贴图，将 `examples/resourcepack` 放到客户端的 `resourcepacks` 目录并启用，将其排在模组资源上方。无需安装示例数据包。在空旷地带执行以下命令。雷脊龙会在地面游荡，不会自然生成。

```mcfunction
/divr entity spawn diversitycore:thunder_ridge ~ ~ ~8
```

[Blockbench 工程](../examples/blockbench/Leijilong.bbmodel) 包含待机、行走和摆尾动画。
构建时 Gradle 剔除工程内嵌贴图。龙身贴图位于[独立资源包](../examples/resourcepack/assets/diversitycore/textures/entity/thunder_ridge.png)。
修改内嵌贴图后需同步导出该 PNG。实体参数及动画层位于 [内置数据](../src/main/resources/data/diversitycore/diversitycore/)。

![雷脊龙模型预览](../examples/blockbench/Leijilong.png)

## 自动刷怪蛋

进入世界后按 E，打开原版「刷怪蛋」分类，或在搜索页输入生物名称，例如「雷脊龙」。在有空间的地面上右键即可生成。内置生物不需要安装样品包。

每个有效的生物定义默认生成一枚蛋。省略 `spawn_egg` 时，名称由生物名和本地化的刷怪蛋格式组成，外观沿用通用蛋。可在实体 JSON 顶层添加以下字段，两个子字段均可单独使用。

```json
{
  "spawn_egg": {
    "name": "item.diversitycore.thunder_ridge_spawn_egg",
    "model": "diversitycore:thunder_ridge_spawn_egg"
  }
}
```

- `name` 可用翻译键或直接写「雷脊龙刷怪蛋」。自定义名称会替换整个默认名称。
- `model` 是物品模型 ID。资源包按原版规则提供[物品定义](../examples/resourcepack/assets/diversitycore/items/thunder_ridge_spawn_egg.json)、[模型](../examples/resourcepack/assets/diversitycore/models/item/thunder_ridge_spawn_egg.json)和 [PNG 贴图](../examples/resourcepack/assets/diversitycore/textures/item/thunder_ridge_spawn_egg.png)。只替换雷脊龙蛋的贴图时，在资源包覆盖 `assets/diversitycore/textures/item/thunder_ridge_spawn_egg.png` 即可。自定义资源需在客户端安装。
- 数据包重载后重新打开创造栏即可看到新目录。资源包更改用 F3+T 重载。已取到手中的蛋保留原物品组件，服务端使用时会重新检查目标生物是否存在。
- 所有变体共用 `diversitycore:datapack_spawn_egg`，使用 `minecraft:custom_data.entity` 区分目标。原有命令创建的蛋继续有效。

## 独立样品

森林精灵、灯翼鳐和翡翠精灵仅随样品包加载。

1. 将 `examples/datapack` 作为单独的文件夹复制到世界的 `datapacks` 目录。文件夹根目录必须直接包含 `pack.mcmeta` 和 `data/`。启动世界或执行 `/reload`。
2. 将 `examples/resourcepack` 复制到客户端的 `resourcepacks` 目录。根目录应包含 `pack.mcmeta` 和 `assets/`。在资源包列表启用。
3. 在空旷的已加载区块，以管理员身份召唤两只实体。准备手册后右键使用，搜索森林精灵或灯翼鳐可以进入各自的实体预览。

```mcfunction
divr entity spawn diversitycore_example:forest_spirit ~ ~ ~4
divr entity spawn diversitycore_example:lantern_ray ~3 ~1 ~4
give @s diversitycore:guidebook[minecraft:custom_data={book:"diversitycore_example:field_guide"}]
give @s diversitycore:datapack_spawn_egg[minecraft:custom_data={entity:"diversitycore_example:lantern_ray"}]
```

野外手册也可用书与橡树树苗合成。用鸡蛋和荧光墨囊可合成灯翼鳐生成蛋。灯翼鳐是会跟随玩家的飞行生物，白天可在主世界平原的草方块上方生成。森林精灵是地面近战生物。

两只生物的数据包 ID 均由 DiversityCore 的通用实体承载。原版实体类型选择器使用 `type=diversitycore:datapack_mob`，会匹配两者。其他模组若要区分它们，应读取 `DatapackMob.logicalId()`。生成命令的逻辑 ID 由服务端查找；客户端资源包只提供模型、纹理、动画和文本。

修改服务端 JSON 后使用 `/reload`，现有生物会更新可应用的定义。模型与动画使用客户端资源包重载。编辑灯翼鳐的源文件可使用 `examples/blockbench/lantern_ray.*.json`，按[模型导出指南](entity-models.md)运行同一个转换器，最后一个参数改为 `lantern_ray`。

Java 扩展与生命周期通知见[数据包扩展 API](datapack-api.md)。

服务端重载按 Minecraft 数据包优先级选择同一逻辑 ID 的定义。首次加载时跳过无效条目。运行中重载若有条目无效，生物和手册各自保留该类最近应用的快照，包括空快照。已经打开的手册继续显示打开时收到的快照。关闭并再次使用手册时，服务端会根据当前手册定义和该玩家的解锁条件重新生成内容。已移除的手册无法重新打开。
