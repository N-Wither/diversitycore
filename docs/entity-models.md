# 实体模型和动画

生物的数据包 JSON 指向客户端资源包中的三个资源 ID。`model` 查找
`assets/<命名空间>/diversitycore/entity_models/<路径>.json`，
`animations` 查找 `assets/<命名空间>/diversitycore/entity_animations/<路径>.json`，
`texture` 使用完整 PNG 资源路径，如
`diversitycore_example:textures/entity/forest_spirit.png`。

## 几何格式

模型需要 `schema: 1`、`texture_width`、`texture_height` 和 `bones`。
骨骼通过唯一的 `name` 标识，可用 `parent` 引用另一骨骼。每个骨骼支持
`pivot`、`rotation`、`scale` 和多个 `cubes`。向量顺序均为 X、Y、Z，
位置单位为模型像素，旋转为度。骨骼的变换相对于父骨骼，方块的 `origin`
相对于所属骨骼。站立实体的地面位于模型 Y=24。方块需要 `origin`、`size`
和盒式展开的纹理坐标 `u`、`v`。无父骨骼的节点直接挂到模型根节点。

加载器拒绝重复骨名、缺失父节点、循环关系、非正尺寸或缩放及越界 UV。
当前文件格式支持使用轴对齐方块构建骨骼；逐面 UV、Mesh 和多材质暂不支持。资源错误会记录到客户端日志，缺失几何显示占位方块。
使用资源包重载更新模型与动画，服务器的数据包重载负责更新实体定义。

## 动画格式

控制器包含 `schema: 1` 和 `states`。状态名支持 `idle`、`walk`、`run`、
`attack`、`hurt`、`death`、`jump`、`swim` 和 `fly`。每个动画包含秒为单位的
`duration`、可选 `loop`、可选 `speed` 和以骨名索引的 `tracks`。每个关键帧有
`time`，并可给出 `translation`、`rotation`、`scale`。关键帧之间线性插值；
平移和旋转叠加于模型初始姿势，缩放相乘。

死亡、受伤和攻击依序优先于移动动画。攻击要求服务端确认命中。控制器可用
`walk_blend_speed` 调整待机到步行的混合强度，用 `run_threshold` 调整跑步阈值。
攻击、受伤和死亡必须为单次动画。
死亡动画会在原版移除实体前结束。超过可显示时间的死亡动画会加速播完，较短的动画会保持最后一帧。

原创样例位于 `examples/resourcepack` 与 `examples/datapack`。安装两个包后，
可以在加载完成的空地从管理员账号执行
`/divr entity spawn diversitycore_example:forest_spirit ~ ~ ~3`。

## 从 Blockbench 导出

1. 新建 **Bedrock Model**，启用 **Box UV**。用 Group 建骨骼层级并设置 pivot，再为方块分配盒式 UV。
2. 保存自己的 `.bbmodel`，通过 **File → Export → Export Bedrock Geometry** 导出 `.geo.json`。森林精灵的可编辑几何源在 `examples/blockbench/forest_spirit.geo.json`，可作为 Bedrock 项目打开并关联示例 PNG。
3. 在 Animate 模式导入旁边的 `forest_spirit.animation.json`，或制作自己的动画。命名 `animation.<名称>.<状态>`，在 Animation 菜单导出 Bedrock 动画。使用数字 XYZ 关键帧和线性插值；导出前检查动画时长和循环选项。
4. 从项目根目录执行转换。PNG 继续保存在资源包的 `assets/<命名空间>/textures/entity/`，数据包的三个资源 ID 无需改成 Bedrock 文件路径。

```sh
python3 tools/convert_blockbench.py \
  examples/blockbench/forest_spirit.geo.json \
  examples/blockbench/forest_spirit.animation.json \
  examples/resourcepack/assets/diversitycore_example forest_spirit
```

转换器接受现代 Bedrock 盒式 UV 几何和 1.8.0 动画导出。支持骨骼旋转及有显式 pivot 的旋转方块、位置/旋转/缩放轨道、循环及单次动画。它会拒绝逐面 UV、镜像、膨胀、网格、Molang 表达式、非线性插值和不连续关键帧。

单个模型或控制器 JSON 文件上限为 1 MiB，使用严格 UTF-8 JSON。资源包重载会替换模型与控制器缓存。缺失模型使用占位几何，缺失纹理使用占位材质，缺失动画使用静止姿势。恢复资源后，世界实体与已打开手册中的预览都通过当前资源缓存查找。当前发布接受自动转换测试与 Minecraft 加载证据，未完成手动 Blockbench GUI 全流程验收。

## 服务端数据包下发骨骼与动作

可直接安装 examples/datapack，执行 `/divr entity spawn diversitycore_example:jade_wisp ~ ~1 ~`。
[翡翠精灵的实体定义](../examples/datapack/data/diversitycore_example/diversitycore/entities/jade_wisp.json) 使用原版绿宝石块贴图。
[对应的骨骼和动作](../examples/datapack/data/diversitycore_example/diversitycore/entity_visuals/jade_wisp.json) 位于
`data/<namespace>/diversitycore/entity_visuals/<path>.json`。文件 ID 与生物定义的 model、animations 分别匹配。
可只提供 model 或 animations，内容沿用上面的完整格式。服务器在登录和 /reload 时向支持该通道的玩家发送所有公开视觉文件。
每个压缩空白后的 JSON 最多 131072 个字符。客户端优先使用有效的服务端定义，缺失或解析失败时查找资源包。
自定义 PNG 放在客户端资源包中。

在 animations 内添加有序 rules 数组。每项用 when 选择 always、ground、swim、fly 或 jump，
用 min_speed 和 max_speed 限制客户端步行动画强度（闭区间），clip 指向 states 中的动作名，可自行命名。
死亡、受伤和攻击优先，随后首个命中的规则以完整权重播放，时间取实体年龄。
没有规则命中时沿用原来的移动选择和待机混合。持续动作应开启 loop。

## 直接使用 Blockbench 工程

在 entity_visuals 下的 JSON 写入 `{"bbmodel":"example:orb"}`，对应文件为
`data/example/diversitycore/entity_models/orb.bbmodel`。服务端读取工程，抽取几何和动画并下发。
直接导入支持 1 MiB 内的方块模型、盒式 UV、嵌套分组、分组旋转及线性数值关键帧
（position、rotation、scale）。单独旋转的方块需移到旋转分组，动画使用单个数据点。
纹理由实体定义的 texture 指定，工程内的 PNG、脚本和外部路径不参与同步。
动作名称取最后一个点之后的部分，须唯一。工程动画写入 states，其他控制字段可放在同一个文件的 animations 对象里。

`transition_ticks` 设置主动作切换的过渡时间（0–100 tick，默认 0）。
切换时保留上一主动作的最后采样姿势，逐步降低其权重并提高当前姿势权重。
`layers` 是最多 16 项的叠加列表。每项指定 clip、骨名数组 bones、可选权重 weight（0–1）及可选阶段 phase。
仅掩码内的骨骼叠加关键帧相对初始姿势的变化，省略阶段时常驻。
示例参考 [翡翠精灵工程](../examples/datapack/data/diversitycore_example/diversitycore/entity_models/jade_wisp.bbmodel)。

在 `entity_visuals` 定义中可选填 `fallback_texture`，例如 `minecraft:textures/block/dark_prismarine.png`。缺少主贴图时，实体渲染和手册预览会优先使用该资源。
