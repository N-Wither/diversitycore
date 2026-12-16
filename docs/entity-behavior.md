# 数据包生物行为

对象 `behavior` 可覆盖生物的默认行为。省略时，`hostile: true` 使用近战攻击玩家，其余使用游荡。原有 `hostile` 字段仍用于自然生成的敌对生物规则。

```json
{
  "provider": "diversitycore:neutral",
  "navigation": "ground",
  "detection_range": 24,
  "attack_range": 2.5,
  "attack_cooldown": 30,
  "persistent": true,
  "fire_immune": false,
  "armor": 4,
  "knockback_resistance": 0.2
}
```

- 内置提供者包括 `wander`、`melee`、`neutral`、`follow_player`、`avoid_player`、`stationary`，命名空间均为 `diversitycore`。中立生物使用原版受伤反击目标，跟随模式选择探测半径内的玩家，静止模式不安装主动移动目标。
- `navigation` 支持 `ground`、`flying`、`aquatic`。飞行使用飞行控制器与飞行寻路，水生使用游泳控制器与水下寻路并可在水中呼吸。自然生成调度器目前采样地表且要求候选位置无液体，水生生物应通过生成蛋、命令或其他模组生成。
- 探测距离和攻击距离以格为单位，攻击冷却以游戏 tick 为单位。攻击仍要求视线可达。
- `target_priority` 可将内置近战或中立反击的目标优先级设为 0–31，数值越低越优先。默认优先级分别为 2 和 1。
- `activity` 支持 `always`（默认）、`day`、`night`，按所在维度的原版室外亮度判定。离开活动时段会暂停行为提供者安装的移动及目标 AI，原版浮水保护继续运行。
- `persistent` 阻止远距离自然清除，`fire_immune` 使用实体的免疫判定。护甲和击退抗性通过原版属性应用。
- 其他模组在初始化时调用 `EntityBehaviorProviders.register(id, provider)`。回调为每个实体安装自己的 Goal，可分别指定行为及目标优先级。未知提供者会导致该 JSON 定义校验失败。重载变更后重新安装目标，并保留实体当前生命值。

行为环境属性和目标安装由 `datapack_behavior` 服务端 GameTest 覆盖。该测试不模拟完整战斗、长程寻路或自然生成。

## 尺寸、声音与初始装备

可选的 `appearance` 对象支持 `scale` 和 `visual_scale`，范围均为 0.25–4，默认为 1。前者按原版实体缩放规则处理碰撞箱和模型，后者只进一步缩放世界中的模型。`eye_height` 以未缩放的格数表示，上限为定义的碰撞箱高度，省略时按原版比例计算。

`ambient_sound`、`hurt_sound` 和 `death_sound` 接受已注册的声音事件 ID。`ambient_particle` 接受已注册且无需额外参数的粒子 ID，存活实体每秒向附近玩家发送一粒。

`equipment` 是由原版装备槽名到物品 ID 的映射，例如 `{"head":"minecraft:carved_pumpkin"}`。装备仅在新实体生成时应用，存档及掉落沿用原版机制。该配置没有为自定义几何增加装备的可视挂点。

## 自然生成

定义的 `natural_spawn` 对象可配置 `dimensions`、`biomes`、`substrates`、`min_y`、`max_y`、`min_light`、`max_light`、`weight`、`min_group`、`max_group`、`population_limit`。生物群系和基底选择器支持 ID 或以 `#` 开头的标签。没有该对象的实体不会自动生成。

顶层 `category` 接受原版生物分类名称。省略时，敌对定义默认使用 `monster`，其余使用 `creature`。显式 `monster` 分类同样受和平难度和怪物生成规则约束。分类可通过定义 API 查询，原版类型选择器仍按共用的承载实体类型工作。

每个维度每 100 tick 最多采样一个候选列，且只使用已加载区块。生物群系和环境匹配后，调度器按 96 格局部范围统计种群；达到上限的物种会在权重抽签前排除。组大小决定目标数量，安全位置不足时实际数量可以更小。一次尝试最多为每个目标成员采样四个位置。

## 组合行为

behavior.goals 最多接受 16 条规则。每项必填 provider 和 priority（0–31，小值优先），
可用 activity（always、day、night）和 min_health、max_health（0–1，包含边界）限制启动和持续运行。
省略顶层 provider 时默认 stationary，顶层 activity 会约束所有规则。
组合模式下需显式加入 wander 才会闲逛。导航、探测距离等参数由同一生物共享。
例如[翡翠精灵](../examples/datapack/data/diversitycore_example/diversitycore/entities/jade_wisp.json)在不同阶段启用不同目标。新增行为算法仍可由 Java 注册为 provider。

## 阶段和响应式行为树

behavior.program.initial 指定起始阶段，phases 用名称映射到阶段，最多 32 个。
每阶段填写 tree 和可选 transitions 数组。每 tick 先按顺序取首个匹配的转移（to 和 when），
最多转移一次，再求值当前树。阶段名和停留 tick 随实体存档，阶段名也发给客户端。
when 中的 min_health、max_health、after_ticks、day、water、target 同时满足时通过。
target 代表已有目标。after_ticks 从进入当前阶段开始计时。

- condition 节点检查 when。所有节点均可带 when。
- goal 节点用 goal 指向 goals 的从零开始的下标，成功时允许该行为参与原版调度。
- selector 依次检查 children，选首个成功分支。
- sequence 要求 children 全部成功，再同时启用其中选出的目标。失败时丢弃该分支的选择。

树最多八层，每层每个组合节点最多 16 个子节点。成功表示条件成立，动作的运行仍由原版 GoalSelector 管理。
顶层 provider 独立运行。使用树完全控制行为时省略它。
[翡翠精灵](../examples/datapack/data/diversitycore_example/diversitycore/entities/jade_wisp.json) 在生命值降至 35% 时进入 panic，
恢复到 50% 时进入 recover，60 tick 后回到 calm。
