# MicetPvP 4.0 的 R3 迁移分支

本分支以 `refactor/kotlin-to-java` 的 `edcc97f` 为基线。后端使用 Java 17 和 MicetSpigot 1.8.8 R3。1.7 客户端由后端的 ViaVersion、ViaBackwards 和原版 ViaRewind 支持。Velocity 使用 Java 21，代理层不重复装 Via。

## 构建

### 自动下载依赖

1. 拉取 `main`，使用 JDK 17 和 Maven 3.9。在 IDEA 中将 Maven Runner 的 JRE 设为 JDK 17，关闭 Maven 离线模式并重新加载项目。
2. 在项目根目录执行 `mvn clean package`。执行 `mvn clean verify` 还会检查打包结果。部署文件为 `target/MicetPvP-4.0.jar`。

Maven 会从 [lib 分支的固定提交](https://github.com/BestBcz/Micet-PotPvP/tree/8e89a5743263676722ba0c28a3a2601a889611c4/lib/repository) 下载缺少的项目依赖并校验文件。缓存位置为 Maven 本地仓库，默认是 `~/.m2/repository`。已有的 `lib` 文件仍可使用。构建时无需先编译其他项目，运行服务器时仍需安装下文列出的插件。

### 手动准备依赖

如果构建机无法访问 `raw.githubusercontent.com`，可以在其他电脑上下载依赖后复制到构建机。

1. 使用 JDK 17，下载 [lib 分支 ZIP](https://github.com/BestBcz/Micet-PotPvP/archive/refs/heads/lib.zip)。将解压出的 `lib` 目录放到项目根目录，与 `pom.xml` 同级。已有 `lib` 时合并目录。
2. 确认 `lib` 下直接包含 `LunarClient-API-4c84083.jar`、`worldedit-bukkit-6.1.jar` 和 `repository` 目录。保留 `repository` 内的目录结构和校验文件。
3. 重新加载 Maven 项目并按上面的步骤构建。

检测到 `lib/repository` 时，Maven 自动启用 `micet-lib`，从该目录解析项目依赖。首次构建请关闭 Maven 离线模式，公共依赖和插件仍由 Maven 下载。无需运行安装脚本或手动修改 `.m2`。

### 从源码构建依赖

需要联调其他项目的本地构建时，可省去 `lib/repository`，按以下步骤准备依赖。

1. 在 MineralBot-Velocity 仓库运行 `./gradlew :bot-identity-contract:test :bot-identity-contract:publishToMavenLocal`。所有项目使用同一 Maven 本地仓库。
2. 按 [MicetSpigot 联测说明](https://github.com/BestBcz/MicetSpigot/blob/main/docs/port-1.8/INTEGRATION.md) 构建核心和固定版本的 PacketEvents 与 Grim Lite。核心打包后执行 `python tools/r3/install-plugin-deps.py`。测试 API 要使用带完整同包类的版本，至少包含核心提交 `888b818`。
3. 在 qLib 的 `main` 分支执行 `mvn clean install`。它同时提供运行时使用的 Fanciful 类。构建 AquaCore 的 `main` 分支，从该项目的根目录安装完整发布包。

```powershell
mvn -N org.apache.maven.plugins:maven-install-plugin:3.1.2:install-file "-Dfile=release/AquaCore.jar" "-DgroupId=net.hylist" "-DartifactId=aquacore-runtime" "-Dversion=3.1.9.1-r3-SNAPSHOT" "-Dpackaging=jar" "-DgeneratePom=true"
```

4. 执行 `mvn clean verify`。若本项目 `lib` 中已有 `LunarClient-API-4c84083.jar` 或 [WorldEdit 6.1](https://dev.bukkit.org/projects/worldedit/files/880435) 的 `worldedit-bukkit-6.1.jar`，将优先使用对应文件。WorldEdit 必须含 R3 适配器。

| 文件 | 本次联测使用的 SHA-256 |
| --- | --- |
| LunarClient-API-4c84083.jar | `57FD0D8D96481C337B771EEAB3CAE3E4AF9DE7A9E14FD4A07EC037241049FA5E` |
| worldedit-bukkit-6.1.jar | `B9D3F0648E47424D66D94081B21A26504DE0FBE6843F3D977C023AEC066D4496` |

## 运行约定

- 必需插件为 packetevents、qLib、AquaCore 和 WorldEdit。不要同时加载 ProtocolLib、旧的 qLib 或内嵌第二份 PacketEvents 的 Grim。当前测试组合为 PacketEvents 2.14.1-micet-addb80e 与 Grim 2.3.74 Lite。
- MicetPvP 只给通过登录认证的对战机器人临时授予 `grim.exempt`。登录被拒、机器人退出或插件停用时撤销。无需为普通玩家或权限组配置该权限。
- LunarClientAPI 是可选运行依赖。它的默认 `kick-player.enabled` 为 true，会在登录数秒后踢出普通客户端。需要同时允许普通玩家和机器人时，应核对该插件的准入设置。联测仅在临时目录中将其设为 false。
- MicetPvP 使用核心提供的 Gson。单独重定位 Jedis 及 commons-pool2，避免与 qLib 混用。重定位目录必须位于命令扫描包 `eu.bcz.micetpvp` 之外。
- 1.7 的 60 格列表只在客户端协议一侧拦截真实名字行。原生玩家资料保留给 ViaRewind 填充实体名称和纹理。1.8 仅同步原生列表中的显示名及页眉页脚。实体隐藏仍保留列表项，完全隐身时不恢复该项。
- 玩家交互、假人、全息点击区、尸体、方块破坏进度和火球朝向同步通过 PacketEvents 处理。只有修改过的包需要显式请求重编码。背包与延迟事件由 qLib 统一分发。

## 全息文字

MicetPvP 用后端已有的 PacketEvents 发送 1.8 隐形标记盔甲架，ViaRewind 负责 1.7 的显示。大厅排行榜、对局 TNT 倒计时、商店、生命方块和绿宝石生成器均可独立显示。旧的 HolographicDisplays、HolographicDisplaysPatch、ProtocolLib 和 PLProtect 均无需安装。

- 原有静态文字保留在 `config/HolographicDisplays/database.yml`。目录按 MicetPvP 数据目录的同级目录定位。每项沿用 `location: world, x, y, z` 和 `lines`，保留 UTF-8 文本、颜色代码和空行。默认行距 0.25 格，有旧版 `config.yml` 时读取 `space-between-lines`。插件只读这些文件。若 HolographicDisplays 本身仍启用，静态显示由该插件负责，以免重叠。
- 内置读取器仅处理普通文字。编辑文件后运行 `/lbholo reload` 可重载旧文字和排行榜。不提供 `/hd`、动画、物品图标或 HolographicDisplays 专用变量。
- ELO 排行榜继续使用 `config/MicetPvP/config.yml` 的 `LeaderboardHolograms.Boards`。请保留原有条目。轮换榜需要支持排位的 Kit，左右键切换时会优先处理准星对准的榜单。对局文字由游戏创建和清理，不写入数据库。
- CaveUHC 开战后，存活玩家连续潜行超过 20 tick 时，头顶会显示跟随移动的公开昵称。本人在第三人称视角下可见，同场能看见该玩家的其他选手和旁观者也可见。站起即移除，重新潜行会重新计时。
- 在旧世界的 48 格内检查显示。首次加载时日志中的 `PacketEvents holograms` 计数只统计旧文字。世界名称需与服务端已加载的世界一致，稍后加载的世界也会显示对应文字。

可在下方隔离联测命令中增加 `--holograms`，验证三个协议的中文旧文字、轮换榜点击、倒计时、移动、清理和重载。同时使用 `--practice` 会验证 Fireball Fight 内真实 TNT 的文字更新和销毁。

## 对局血量与判负

- 与 MicetSpigot `64a4481` 或包含补丁 0026 的后续版本配套使用。核心先写入致死血量，再触发死亡事件，插件恢复的生命值会保留。这样既能结算胜负和击杀特效，也能避免触发客户端死亡界面。
- 名下分数使用 R3 的记分板更新和移除构造器，只发给本场持有 HealthDisplay 的玩家和旁观者。普通模式取生命值与吸收血量之和向上取整，Boxing 和 BlockFight 沿用剩余命中数。
- 经验球音效沿用 1.7 版逻辑。只有 BlockFight 虚空得分时，MicetPvP 才会向场内存活玩家和旁观者播放一次经验球音效（音调 1.2）。Party 详情、拆床、击杀、复活和淘汰均不额外播放。聊天中的玩家名保持原样，客户端仍可自行播放提及提醒。
- 普通淘汰保留生存模式并关闭飞行。BedFight、FireballFight 和 EmeraldRush 在可复活倒计时内允许飞行，复活时关闭。主动旁观保留飞行。虚空判负后在本队出生点等待结算，结束后回大厅。

## 登录与菜单排查

- 登录时在 `PlayerJoinEvent` 内发放大厅物品，使 R3 第一份背包数据就包含两把排队剑、指南针和设置书。20 tick 后只对仍在大厅、存活且未打开菜单的同一生存玩家检查一次。背包和装备全空才重新发放，否则只同步当前内容。对局结束回大厅仍延迟两刻处理。
- Practice 菜单通过 Bukkit 的 `openInventory` 打开。测试检查客户端实际收到的窗口类型、格数、物品和按钮跳转。协议 4 和 5 的箱子窗口类型应为 0，旧插件发出的 `minecraft:generic_9xN` 经 ViaRewind 转换后类型为 255，导致 1.7 玩家打不开菜单。
- 隔离测试中，Velocity 3.5.1 build 615 单独加载 LimboAPI 1.1.27-SNAPSHOT（b845d00）会使协议 47 在收到压缩设置后等待至超时。若其他插件需要该组件，请在隔离代理验证兼容组合，保留正式认证流程。代理端 PacketEvents 2.11.2 在协议 4 出现 UUID 解析失败，当前 MineralBot-Velocity 不依赖该组件。后端的 PacketEvents 仍为必需。
- 如果移除不兼容的代理组件后仍停在登录阶段，可在测试代理把 SkinsRestorer 15.11.0 的 `advanced.disableOnJoinSkins` 临时设为 `true`，对照登录耗时。此项会停用进服自动应用皮肤。正式代理的皮肤服务连通性需要单独检查。

## 本机隔离联测

脚本优先使用项目 `lib` 中的 WorldEdit 和 LunarClient API，再查找 Maven 本地仓库。使用自定义仓库时可传入 `--maven-repo 仓库路径`。

先在相邻目录构建 qLib、AquaCore、Killeffect 的迁移分支。核心目录需有对应的 Via 系列、PacketEvents、Grim Lite 和可选的 Velocity。以下命令适用于已接受 Minecraft EULA 的测试环境。

```powershell
mvn -f tools/stores/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies
python -B tools/r3-test.py --core $core --eula-agreed --lunar
python -B tools/r3-test.py --core $core --eula-agreed --velocity "$core/reference-1.8/plugins/velocity.jar" --proxy-java "$env:JAVA21_HOME/bin/java.exe"
```

脚本在回环地址运行内存 MongoDB 和三套临时 Redis，分别供 LocalRedis、BackboneRedis 和 AquaCore 使用。MicetPvP 使用固定库名 `MicetPvP`，只改 `Mongo.Database` 无法隔离数据。AquaCore 账号使用临时平面文件，qLib 使用测试模式。脚本为转发和机器人准入生成本次进程专用的密钥。整个目录位于核心的 `target/r3-smoke`，请勿复制到生产。

在相邻项目 MineralBot-Velocity 的 `main` 分支用 Java 21 执行 `./gradlew :bot-velocity:shadowJar`。回到本项目，Java 17 启动后端并指定 Java 21 启动代理。

```powershell
$bot = "../MineralBot-Velocity/bot-velocity/build/libs/bot-velocity-6.7-SNAPSHOT-all.jar"
python -B tools/r3-test.py --core $core --eula-agreed --velocity "$core/reference-1.8/plugins/velocity.jar" --proxy-java "$env:JAVA21_HOME/bin/java.exe" --lunar --bot $bot
```

`--bot` 自动开启 `--practice`，先通过机器人接口请求 NODEBUFF 并检查协议 5 机器人入场和清理。开战后通过 Grim API 验证机器人已豁免，真人对手仍受检测。可加 `--bridge ../MicetSiteBridge/build/MicetSiteBridge.jar` 验证桥接插件加载，测试时关闭网站同步。仅用 `--practice` 会跳过机器人场。两种方式都会让协议 4 的旁观者重新加入，安排协议 5 和 47 的玩家进入 NODEBUFF，检查头顶分数与普通淘汰。随后测试 BedFight、FireballFight、EmeraldRush、BlockFight 和 SkyWars 的虚空判负，再复用同一场地进行 CLASSIC。协议客户端选择 Kit 并读取分数、飞行权限、血量和重生包。临时插件驱动匹配、旁观、跨越虚空线的移动事件和认输，并监测结算传送次数。每轮都修改地形，核对房间释放与快照还原，并读取上局持有的 Block 验证旧引用。

临时内存服务不覆盖真实数据库的持久化、重启恢复、故障重试或历史数据清理。联测检查客户端收发的数据包，画面效果和反作弊准确率仍需实机验证。
