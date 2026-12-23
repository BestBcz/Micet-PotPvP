# Micet-PotPvP 四模式开发与重构最终实施计划（已定稿导出）

> **状态**：需求、玩法、FFA 矩阵与 Minemen Club 1.8 原版装备已全部定稿并同步导出，**暂未执行任何业务代码修改**。
> - 配套 MongoDB Kit 导入文件：`docs/MicetPvP.kitTypes.updated.json`

---

## 一、需求总览与能力矩阵

本次计划在 `Micet-PotPvP`（Java 8 / mSpigot 1.7.10-R0.1-SNAPSHOT / 1.7 & 1.8 双协议兼容）中完成以下四项工作，**完整保留现有 `TopFight` 与 `BedFight` 行为不变**：

| 模式 | `KitType` 识别规则（忽略大小写与 `_`/`-`） | 专属地图字段 (`ArenaSchematic`) | 支持队伍形态 | Party FFA | Bot 对战 |
| :--- | :--- | :--- | :--- | :---: | :---: |
| **Fireball Fight** | `isFireballFight()` → `FireballFight` / `FBF` | `fireballFightOnly`（独立于 `bedFightOnly`） | 仅 2 队（1v1 / 2v2 / Party Split / Duel / Ranked） | **不支持** | 暂不接入 |
| **Block Fight（重构 `PLACEMENT`）** | `isBlockFight()` → `Placement` / `BlockPlacement` / `BlockFight` | `blockFightOnly` | 2 队（1v1 / 2v2 / Party Split）**+ 多队 Party FFA** | **支持** | 暂不接入 |
| **Emerald Rush** | `isEmeraldRush()` → `EmeraldRush` | `emeraldRushOnly` | 仅 2 队（1v1 / 2v2 / Party Split / Duel / Ranked） | **不支持** | 暂不接入 |
| **SkyWars（纯 MMC Practice）** | `isSkyWars()` → `SkyWars` | `skyWarsOnly` | 2 队（1v1 / 2v2 / Party Split / Duel / Ranked）**+ 多队 Party FFA** | **支持** | 暂不接入 |
| **TopFight（现有）** | `isTopFight()` → `TopFight`（保持原逻辑不变） | `topFightOnly`（保持不变） | 保持不变 | 保持不变 | 保持不变 |

---

## 二、四模式最终玩法与 Minemen Club 1.8 同步装备规格

### 1. Fireball Fight（版本 B：新版 Minemen Club 1.8 实机规格，不支持 FFA）

- **同步 Kit（`FireballFight`）**：
  - **护甲**：全套队色皮革甲（`Protection I` + `Unbreaking III`，开赛与复活自动染蓝/红）
  - **背包**：石剑 ×1（`Unbreaking III`）、队色羊毛 ×64、末地石 ×8、**火球 ×6**、**TNT ×2**、梯子 ×8、木镐 ×1（`Efficiency I` + `Unbreaking III`）、木斧 ×1（`Efficiency I` + `Unbreaking III`）、剪刀 ×1、**橡木木板 ×8**
- **对局流程与胜负**：
  - 严格 2 队（蓝队 vs 红队），开局自动扫描两队出生点最近的 `BED_BLOCK`（双格床完整记录）及周边 `3×3×3` 初始 `WOOD`/`ENDER_STONE` 防御方块。
  - 床存活时死亡触发无死亡界面的假死尸体动画 + 3 秒（60 ticks）飞行观战复活 + 1.5 秒（30 ticks）双向出生保护 + 自动恢复所选/默认 Kit 并染蓝/红队色。
  - 敌方挖毁床后双格无掉落清除、广播 `BED DESTRUCTION`、全员播放 `ENDERDRAGON_GROWL` 音效；此后死亡为 `FINAL KILL!!` 直接淘汰，最后存活队伍获胜。
- **火球机制**：
  - 右键手持 `Material.FIREBALL` 消耗 1 个，沿准星方向高速直线发射 `Fireball`（冷却默认 `10 ticks / 0.5s`；倒计时与复活期禁发）。
  - 关闭引燃（`setIsIncendiary(false)` 并在 `BasicPreventionListener` 取消火球/爆炸生火）。
  - **破坏白名单**：爆炸仅破坏玩家放置方块及床周边初始木板/末地石防御；**绝不破坏地图原生地形与 `BED_BLOCK`**（床必须手动挖毁）。
  - **火球跳物理**：绕过 `MatchGeneralListener` 对自伤的拦截，计算爆炸中心至受影响玩家的向量施加可配置水平/垂直推力；限制自伤极低（默认 `1.5` HP），敌方伤害适中（默认 `4.0` HP）并写入 `lastDamagers` 以便落虚空计击杀。
- **自动引燃 TNT**：
  - 放置 `Material.TNT` 立刻移除方块并生成 `TNTPrimed`（默认引信 `70 ticks / 3.5s`），上方通过 `MatchHologramHelper` 显示实时倒计时浮空字（`&e3.45` → `&c0.50`）；爆炸共用方块白名单与自伤/击退物理（支持 TNT 跳）。
- **其他规则**：
  - 免疫摔落伤害；出生点 `3×2×3` 禁放方块；建筑上限出生点 `Y + 10`（超限提示 `You can't place at build limit!` 并即时纠正客户端幽灵方块）；虚空判定为出生点 `Y - 15`。
  - 计分板与 Tablist：时长、红/蓝队床状态（`✔`/`✘`）+ Ping + `(You)`、击杀数。

---

### 2. Placement 重构 → Minemen Club Block Fight（支持 2 队与 Party FFA）

- **同步 Kit（`_id: "PLACEMENT"`）**：
  - **护甲**：全套队色皮革甲（`Protection I` + `Unbreaking III`，自动染队色，支持 FFA 16 色）
  - **背包**：木剑 ×1（无附魔，运行时自动 `Unbreakable`）、队色羊毛 ×128（**2 组 ×64**）、**末地石 ×16**、**梯子 ×12**、木镐 ×1（`Efficiency I` + `Unbreaking III`）、木斧 ×1（`Efficiency I` + `Unbreaking III`）、剪刀 ×1
- **核心胜负与零伤害机制**：
  - 开局播报：`"Practice Block Placement PvP on a middle island! First to 50 hits wins!"`
  - **先达 50 Hits 获胜**（可在 `config.yml` 配置上限）。
  - **零伤害近战**：普攻命中敌人伤害设为 `0.0D`，复用 500ms（10 ticks）有效命中冷却防连点刷次；免疫摔落、火焰、仙人掌等环境伤害；武器/工具/护甲自动附加 `Unbreakable`。
  - **虚空罚分（+10 Hits）与瞬时复活**：
    - 存活玩家跌落虚空（出生点 `Y - 15` 或地图 `bounds.getLowerY()` 以下）时，**无论主动跳虚空还是被打落虚空**：
      - **2 队模式（1v1 / 2v2 / Party Split）**：直接给对方队伍 **+10 Hits**。
      - **多队 Party FFA（3+ 队）**：若 `lastDamagers` 存在有效敌方攻击者，则该攻击者队伍 **+10 Hits**；若无攻击者（纯主动跳虚空），则给**其余所有存活对手各 +10 Hits**（若多人同时 ≥50 则按最高总 Hits 决胜）。
    - 达标 `≥ 50 Hits` 立即结算胜负；未决胜则落空玩家**立即瞬移回己方出生点**（FFA 回各自 FFA 出生点），清空动量与坠落距离、补满全部羊毛/末地石/梯子并染队色，赋予 `30 ticks (1.5s)` 双向出生保护。
- **方块 8 秒自动渐碎消失（Block Decay）**：
  - 玩家放置的方块默认存活 **8 秒（160 ticks）**；最后 **3 秒（60 ticks）** 由 `BlockDecayTracker` 发送 NMS `PacketPlayOutBlockBreakAnimation`（0..9 级裂纹）给局内玩家及旁观者；到期后发送 `-1` 清除裂纹、置为 `AIR` 并从 `placedBlocks` 移除。提前被挖毁则即时取消。
  - 出生点 `3×2×3` 禁放方块，建筑高度上限 `spawnY + 10`。
- **计分板、头顶计数与 Tablist**：
  - **2 队计分板**：`Duration`、`Hits: (+差值)`、`You: <N>/50`、`Them: <N>/50`、`Combo: <N>`、`Your Ping`、`Their Ping`。
  - **Party FFA 计分板**：`Duration`、`Your Hits: <N>/50`、`Leader: <name> (<M>/50)`、`Combo: <N>`、`Ping`。
  - **头顶 `BELOW_NAME`**：2 队显示剩余可挨打数（`50 - 敌方 Hits`）；FFA 显示剩余数。
  - **Tablist**：显示 `Hits: <N>/50`。

---

### 3. Emerald Rush（对齐 Minemen Club Emerald Rush，不支持 FFA）

- **同步初始 Kit（`EmeraldRush`）**：
  - **护甲**：全套队色皮革甲（3.5 格护甲，`Unbreaking III`，自动染蓝/红）
  - **背包**：石剑 ×1（无附魔）、队色羊毛 ×64、木镐 ×1（`Efficiency I` + `Unbreaking III`）、木斧 ×1（`Efficiency I` + `Unbreaking III`）、剪刀 ×1
- **自动建图扫描约定**：
  - **基地 Life Block**：开局扫描竞技场所有 `EMERALD_BLOCK`，取距 Team 1（蓝）与 Team 2（红）出生点各最近的 1 个 `EMERALD_BLOCK`。
  - **绿宝石生成器**：其余全部 `EMERALD_BLOCK` 与 `EMERALD_ORE` 自动识别为 **Emerald Generator**（按距地图中心水平距离自动区分中岛 `12s` / 侧岛 `18s` 产出间隔）。
  - **Shop 村民点位**：扫描各队出生点 12 格内最近的 `GOLD_BLOCK` 作为村民位置（若无则自动取出生点旁 2 格安全地面）。
- **生命数（Lives）与胜负规则**：
  - 开局每队 **8 条命（Lives）**，兼具复活次数与商店货币双重职能。
  - **玩家死亡/落虚空**：`-1 Life`。扣减前有命（`≥ 1`）则进入 3 秒观战复活 + 1.5 秒出生保护；在 **0 命（最终命）** 时死亡触发 `FINAL KILL!!` 直接淘汰。
  - **挖毁敌方基地 Life Block**：敌方 `-1 Life`，全局播报 `BLOCK DESTRUCTION > Blue/Red Life Block was destroyed by <player>!` + `ENDERDRAGON_GROWL` 音效。敌方仍有 `> 0` 命时 Life Block 进入 **3 秒冷却**后自动重生；命数归 `0` 时 Life Block 永久消失（计分板 `&c✘`）。禁挖己方 Life Block，爆炸不可炸毁 Life Block。
- **绿宝石生成与上交**：
  - 生成器按周期产出 `EMERALD` 掉落物（上限 4 颗防堆积），上方浮空字实时显示 `Emerald Spawning in 00:XX`。
  - 玩家携带绿宝石靠近（`≤ 2.5` 格）或右键己方 Life Block 时：`lives > 0` 自动全部兑换为等量 `+1 Life`（可突破 8 上限）；`lives == 0` 时不再回命，保留在背包中直接作为商店货币（1 绿宝石 = 1 Life）。
- **基地商店（Shop NPC + 6 行 GUI）与死亡装备保留（MMC 风格）**：
  - 无敌静止 `Villager` NPC（在 `BasicPreventionListener` 仅放行带插件标记的 `SpawnReason.CUSTOM` 生成），右键打开 6 行商店 GUI。
  - 商店默认商品与可配置价格：
    - 队色羊毛 ×64（`1`）、橡木木板 ×16（`1`）、末地石 ×12（`1`）
    - 金苹果 ×1（`1`）、雪球 ×8（`1`）、速度 II 药水（`1`）、跳跃提升药水（`1`）
    - 铁剑（`1`）、火球 ×1（`1`）、TNT ×1（`1`）、**搭路蛋 Bridge Egg ×1**（`2`，飞行轨迹下方铺设队色羊毛桥，最长 25 格）
    - 弓 + 8 箭（`2`）、钻石镐效率 II（`2`）、钻石剑（`2`）、**铁甲升级（3 Lives，永久保留）**、末影珍珠 ×1（`3`）、**钻石甲升级（6 Lives，永久保留至赛终）**
  - **死亡装备保留（MMC 风格）**：复活时**永久保留已购最高护甲升级（铁甲/钻石甲）**，重置基础出生套（石剑、队色羊毛、基础工具），**清空**所有消耗品与非永久武器（火球/TNT/搭路蛋/金苹果/珍珠/弓箭/药水/雪球/铁剑/钻剑/钻镐）。
- **其他规则**：
  - 免疫摔落伤害；火球与 TNT 共用 `ExplosiveCombatHelper`；出生点 `3×2×3` 防封堵、建筑上限 `spawnY + 10`、虚空 `spawnY - 15`。
  - 计分板：`Duration`、`Lives`、`You: <N>`、`Them: <N>`（0 命显示 `&c✘`）、`Your Ping`、`Their Ping`。

---

### 4. SkyWars（纯 Minemen Club Practice 1.8 实机规格，无箱子无笼子，支持 FFA）

- **同步 Kit（`SkyWars`）**：
  - **护甲**：全套附魔钻石甲（头/胸/腿 `Protection II + Unbreaking III`，靴 `Protection II + Feather Falling II + Unbreaking III`）
  - **背包（共 18 格物品）**：
    - 钻石剑 ×1（`Sharpness I + Unbreaking III`）、钓鱼竿 ×1（`Unbreaking III`）、钻石镐 ×1（`Efficiency III + Unbreaking III`）、钻石斧 ×1
    - 雪球 ×48（3 组 ×16）、鸡蛋 ×16、末影珍珠 ×1
    - **岩浆桶 ×2**、**水桶 ×2**、**打火石 ×1**、**石头（Stone）×128（2 组 ×64）**
    - 金苹果 ×3、**喷溅型迅捷药水 II（Speed II，0:25）×1**
- **核心规则**：
  - **无箱子开箱流程、无开局玻璃笼**；倒计时保留标准 5 秒 Kit 选择书，开赛未点击自动发放默认 Kit。
  - **支持 2 队及多队 Party FFA**：Party FFA 优先读取地图 `eventSpawns`（Creeper 头颅多岛出生点），数量不足时回退 `PartyFfaSpawns.resolve(...)`。
  - **建筑与破坏**：允许竞技场有效边界内任意放置方块、水/岩浆与打火石（不走 6 格邻接限制），允许破坏除 `BEDROCK` 外的任意方块；赛后 `Arena.restore()` 快照无损复原。
  - **虚空淘汰**：单命淘汰，低于最低出生点 `Y - 15` 或地图 `bounds.getLowerY()` 立即淘汰并触发 `lastDamagers` 归属与击杀特效。
  - **计分板与 Tablist**：复用标准 Duel / PartySplit / PartyFFA 计分板与 `GOLDEN_APPLE` Tab 指标。

---

## 三、架构设计与代码改动清单

### 阶段 1：共享基础设施（`eu.bcz.micetpvp.mode.shared`）
- `[NEW] ModeConfig.java`
- `[NEW] MatchHologramHelper.java`
- `[NEW] ExplosiveCombatHelper.java`
- `[NEW] BridgeEggHelper.java`

### 阶段 2：四个独立模式包
1. `eu.bcz.micetpvp.fireballfight`：`FireballFightMatchData.java`、`FireballFightListener.java`
2. `eu.bcz.micetpvp.blockfight`：`BlockDecayTracker.java`、`BlockFightMatchData.java`、`BlockFightListener.java`
3. `eu.bcz.micetpvp.emeraldrush`：`EmeraldGenerator.java`、`EmeraldRushShopItem.java`、`EmeraldRushShopMenu.java`、`EmeraldRushMatchData.java`、`EmeraldRushListener.java`
4. `eu.bcz.micetpvp.skywars`：`SkyWarsMatchData.java`、`SkyWarsListener.java`

### 阶段 3：核心系统集成（`[MODIFY]` 清单）

| 文件 | 修改要点 |
| :--- | :--- |
| `src/main/java/eu/bcz/micetpvp/kittype/KitType.java` | 新增 `isFireballFight()`、`isBlockFight()`、`isEmeraldRush()`、`isSkyWars()`；保持 `isBedFight()` / `isTopFight()` 不变。 |
| `src/main/java/eu/bcz/micetpvp/kit/Kit.java` | 为 `isBlockFight()` 启用装备/武器/工具 `Unbreakable`。 |
| `src/main/java/eu/bcz/micetpvp/arena/ArenaSchematic.java` & `ManageSchematicMenu.java` | 新增 `fireballFightOnly`、`blockFightOnly`、`emeraldRushOnly`、`skyWarsOnly` 及 slot `31`–`34` 按钮。 |
| `src/main/resources/lang/en_US.yml` & `zh_CN.yml` | 双语严格同步新增 4 个菜单键，确保 `MenuCatalogTest` 通过。 |
| `src/main/java/eu/bcz/micetpvp/match/Match.java` | 挂载 4 个模式 Runtime Data；扩展 `allowsBuilding()`、`canBeBroken()`；新增 `unrecordPlacedBlock(Block)` 与 `finishWithWinner(MatchTeam, MatchEndReason)`。 |
| `src/main/java/eu/bcz/micetpvp/match/MatchHandler.java` | 注册 4 个监听器；`canUseSchematic` 双向隔离 4 个新地图标签；拒绝 FFA 启动 `BedFight`/`FireballFight`/`EmeraldRush`，**放行 `BlockFight` 与 `SkyWars` 启动 Party FFA**。 |
| `src/main/java/eu/bcz/micetpvp/match/MatchBuildRules.java` & `MatchBuildListener.java` | 集成 4 模式放/拆规则、高度上限与幽灵方块纠正、BlockFight 衰减注册/注销、复活期拦截、SkyWars 全图可破坏与水/岩浆/打火石放行。 |
| `src/main/java/eu/bcz/micetpvp/match/listener/MatchGeneralListener.java` | 集成虚空判定、免摔落伤害（FireballFight/BlockFight/EmeraldRush）、BlockFight 零伤害与环境免伤、火球/TNT 自伤放行、非最终死亡分流。 |
| `src/main/java/eu/bcz/micetpvp/match/listener/MatchStatsListener.java` & `MatchHealthDisplayListener.java` | BlockFight 500ms 命中计次、50 Hits 决胜与头顶 `BELOW_NAME` 剩余 Hits 显示。 |
| `src/main/java/eu/bcz/micetpvp/match/listener/MatchCountdownListener.java` | 倒计时拦截 `FIREBALL`、`EGG` 投掷与 `TNT` 放置。 |
| `src/main/java/eu/bcz/micetpvp/match/listener/MatchDeathMessageListener.java` | 兼容 FireballFight 与 EmeraldRush 的 `resolveKiller` 及 `FINAL KILL!!` 播报。 |
| `src/main/java/eu/bcz/micetpvp/listener/BasicPreventionListener.java` & `ArenaItemResetListener.java` | 放行插件商店村民（`SpawnReason.CUSTOM`）；仅取消 `LIGHTNING`/`FIREBALL`/`EXPLOSION` 生火；释放竞技场时清理残留投掷物、TNT 与商店村民。 |
| `src/main/java/eu/bcz/micetpvp/match/listener/KitSelectionListener.java` | 缓存 4 模式所选 Kit 并为 FireballFight/BlockFight/EmeraldRush 即时染队色。 |
| `src/main/java/eu/bcz/micetpvp/scoreboard/MatchScoreGetter.java` & `TablistHandler.java` | 新增 FireballFight、BlockFight（2 队 + FFA）、EmeraldRush 专属计分板与 4 模式 Tab 指标。 |
| `src/main/java/eu/bcz/micetpvp/party/command/PartyFfaCommand.java` | 过滤条件更新为 `kit -> !kit.isBedFight() && !kit.isFireballFight() && !kit.isEmeraldRush()`（**Placement/BlockFight、SkyWars 与 TopFight 均允许 FFA**）。 |
| `src/main/resources/config.yml` | 新增 `Modes:` 完整可调参数段。 |

---

## 四、`config.yml` 配置结构草案

```yaml
Modes:
  FireballFight:
    RespawnDelayTicks: 60
    SpawnProtectionTicks: 30
    VoidDistanceBelowSpawn: 15
    MaxBuildHeightAboveSpawn: 10
    FireballCooldownTicks: 10
    FireballSpeed: 1.5
    FireballYield: 2.2
    FireballHorizontalKnockback: 1.35
    FireballVerticalKnockback: 1.05
    FireballSelfDamage: 1.5
    FireballEnemyDamage: 4.0
    TntFuseTicks: 70
    TntYield: 3.0
    TntHorizontalKnockback: 1.55
    TntVerticalKnockback: 1.15
    TntSelfDamage: 2.0
    TntEnemyDamage: 5.0

  BlockFight:
    HitLimit: 50
    VoidPenaltyHits: 10
    HitCooldownMillis: 500
    SpawnProtectionTicks: 30
    VoidDistanceBelowSpawn: 15
    MaxBuildHeightAboveSpawn: 10
    BlockDecaySeconds: 8
    BlockDecayCrackSeconds: 3

  EmeraldRush:
    StartingLives: 8
    RespawnDelayTicks: 60
    SpawnProtectionTicks: 30
    LifeBlockRespawnSeconds: 3
    VoidDistanceBelowSpawn: 15
    MaxBuildHeightAboveSpawn: 10
    MidGeneratorIntervalSeconds: 12
    SideGeneratorIntervalSeconds: 18
    GeneratorMaxNearbyDrops: 4
    DepositRadius: 2.5
    BridgeEggMaxBlocks: 25
    ShopCosts:
      Wool64: 1
      Planks16: 1
      EndStone12: 1
      GoldenApple: 1
      Snowballs8: 1
      SpeedPotion: 1
      JumpPotion: 1
      IronSword: 1
      Fireball: 1
      Tnt: 1
      BridgeEgg: 2
      BowAndArrows: 2
      DiamondPickaxe: 2
      DiamondSword: 2
      IronArmor: 3
      EnderPearl: 3
      DiamondArmor: 6

  SkyWars:
    VoidDistanceBelowSpawn: 15
    TntFuseTicks: 40
```

---

## 五、已导出的 MongoDB Kit 数据库变更说明

已基于你提供的 `MicetPvP.kitTypes.json`（原 18 条记录）完整保留其余 17 条不动，导出至 `docs/MicetPvP.kitTypes.updated.json`（共 21 条记录）：

1. **修改 `_id: "PLACEMENT"`**：更新为 MMC Block Fight 原版装备（全附魔皮革甲、木剑、2×64 羊毛、16 末地石、12 梯子、效率 I 木镐/木斧、剪刀，`knockbackProfile: "bedfight"`，`botDuelEnabled: false`）。
2. **新增 `_id: "FireballFight"`**：版本 B 新版 MMC 实机装备（全附魔皮革甲、耐久 III 石剑、64 羊毛、8 末地石、6 火球、2 TNT、8 梯子、效率 I 木镐/木斧、剪刀、8 橡木木板；图标 `385:0` 火焰弹）。
3. **新增 `_id: "EmeraldRush"`**：MMC 实机开局装备（全皮革甲、无附魔石剑、64 羊毛、效率 I 木镐/木斧、剪刀；图标 `388:0` 绿宝石）。
4. **新增 `_id: "SkyWars"`**：MMC Classic 1.8 Practice SkyWars 实机装备（全附魔钻甲、锋利 I 钻剑、鱼竿、48 雪球、16 鸡蛋、1 末影珍珠、2 岩浆桶、2 水桶、打火石、2×64 石头、3 金苹果、0:25 喷溅速度 II 药水、效率 III 钻镐、钻斧；图标 `381:0` 末影之眼，`knockbackProfile: "builduhc"`）。

---

## 六、验证与测试计划（后续执行阶段）

```powershell
mvn test
mvn verify
```

- **新增单元测试**：`FireballFightRulesTest`、`BlockFightRulesTest`（含 2 队 & FFA 虚空规则）、`EmeraldRushStateTest`、`SkyWarsRulesTest`（含 2 队 & FFA 出生与破坏规则），并扩展 `MapAllocationRulesTest` 与验证 `MenuCatalogTest`。
- **实服手工回归**：确认 `TopFight`/`BedFight` 零回归；逐项验收四个模式的队列、Duel、Party Split、BlockFight & SkyWars Party FFA、赛终清理与地图快照还原。
