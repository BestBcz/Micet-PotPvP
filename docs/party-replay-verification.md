# Party / FFA / TopFight / Replay 修改与验证记录

基线：05ea402（与方案审阅版本一致）。修改保持在工作区，未创建提交。

## 实现

- Match 使用 transient MatchContext 区分 Party FFA、双方 Party、分队、带平衡 Bot 分队、Party Bot Fight、Solo Bot Duel。运行时上下文不写入 Mongo。
- Party Replay 使用独立会话，双方 Party 共用会话；记录来源比赛、partyId、阵容版本与成员集合、原始队伍顺序，以及 Bot 配置。
- 队长交接保留会话并更新物品权限；join/leave/kick/disband 使会话失效。即使离开后重新加入、恢复相同成员集合，也不会复活旧会话。
- Party vs Party 第一次点击请求，对方当前队长点击接受；FFA 与 Split 直接重开。Bot 重赛重新请求实例，保留真人分队、难度、延迟、数量和所在队伍。
- 仅当前 Party Leader 获得 Play Again，成员与 Bot 不获得 Solo Rematch。Solo Bot Duel 保留真人重赛，并禁止缺失 Bot 数据时退化为普通队列。
- 校验允许 ENDING / TERMINATED，拒绝活动比赛、队列、Tournament、冲突 Bot 请求；异步 Bot 到齐后重新校验。
- 安全出生点与 Arena 确认后才清理旧比赛缓存；保留旧比赛 terminate 的条件移除语义。旧会话定时任务不会清理新比赛的物品。
- 普通成员邀请仍交给队长确认。确认请求以 Party UUID 和令牌绑定，正式邀请接受链接以 Party UUID 解析，队长变化不改变邀请目标 Party。
- BedFight 从 FFA 菜单隐藏并保留两队 invariant。TopFight 使用稳定 16 色 palette，羊毛与皮甲共用映射，前两队保持 Blue/Red。
- Party FFA 使用观察者出生位置为中心、半径 2 格的圆形分布，水平面朝中心，向下寻找安全地面；失败释放 Arena 并反馈错误。
- 修复两人 FFA 计分板、比赛描述、观战菜单。修复 devffa 非正队伍大小导致循环的问题。

## 自动验证

Java 8（本机 Azul 1.8.0_502）下编译、测试、Shade 打包成功。共 8 项 JUnit 测试，0 failures / 0 errors / 0 skipped：

- 两人 FFA 对置、相距 4 格、朝向圆心。
- 32 队 FFA 圆周顺序与半径。
- 无安全地面返回失败。
- 队长变化保留阵容快照，离队再加入无法复活旧版本。
- Bot 真人分队与配置快照不可被输入集合修改。
- Blue / Red / Green / Cyan 与 palette 溢出循环。
- Bot 重赛保留真人分队并使用新 UUID。
- Solo Bot Duel 真人不会被标记为 Bot。

构建命令（PowerShell）：

    $env:JAVA_HOME='C:UsersXOS.jdksazul-1.8.0_502'
    mvn -o package '-Dmaven.compiler.useIncrementalCompilation=false'

首次在线 package 已补齐 Shade 依赖，之后离线打包成功。禁用 Maven Java 增量编译以避免该 Java/Kotlin 混合项目中 Kotlin 输出在 Java 编译阶段不可见的问题。默认 Java 22 构建尝试出现 Kotlin 类型不可见错误；实际验证使用目标 Java 8 环境，未修改 pom.xml。

输出：target/MicetPvP-3.1.jar（含 Shade 依赖）。
日志：target/party-final-build.log。
JUnit 报告：target/surefire-reports。
git diff --check 通过。已检查 startMatch、REQUEUE_ITEM、RematchItems、pushData、两队索引、TopFight/BedFight 相关入口。

## 仍需 Minecraft 服务器验证

以下是人工验收步骤，未在真实 Minecraft 客户端/服务器上执行，自动测试不代替这些场景：

| 方案项 | 服务器验证 |
| --- | --- |
| A | A 为队长、B 为成员；B 邀请 C，确认前 C 无正式邀请；换队长后仅新队长能确认；B 离队旧请求失效；正式邀请换队长仍加入同一 Party。 |
| B–E | FFA 不显示 BedFight；两人/四人 TopFight 出生、朝向、羊毛和四件皮甲颜色；淘汰到最后一队正常结束；两队 BedFight 行为保持。 |
| F–G | FFA 重赛保持队伍顺序；Split 保持真人分队；仅 Leader 有 Paper。 |
| H | 双方 Party 先请求后接受、重复请求等待、换队长接管、任一方换人使双方失效。 |
| I–J | Party Bot Fight 与平衡 Bot 分队保持配置、真人分队和 Bot 队伍位置；每次重赛生成新 Bot；连接等待期间换人后不能开赛。 |
| K–L | Solo Bot Duel 真人仍能再玩；Bot 无 Paper/Rematch；Solo Duel REQUEST/SENT/ACCEPT 和 Ranked 策略回归。 |
| M | ENDING 阶段直接重赛，旧比赛 terminate 后不会把新比赛成员送回大厅。 |
| N | 提前回大厅、死亡观战、库存刷新、换队长、30 秒超时、join/leave/kick/disband 均无失效 Paper；旧超时不影响新比赛。 |

地面解析采取保守策略：要求脚部、头部为空气，下方为完整遮挡方块；若中心下方只有不完整方块或无可站立地面，开赛会失败并提示。需要用实际 Arena 检查中心配置。

## 改动文件

- src/main/java/eu/bcz/micetpvp/Micet/botduel/BotDuelHandler.java
- src/main/java/eu/bcz/micetpvp/Micet/botduel/PendingBotMatch.java
- src/main/java/eu/bcz/micetpvp/Micet/listener/MatchRequeueListener.java
- src/main/java/eu/bcz/micetpvp/duel/command/AcceptCommand.java
- src/main/java/eu/bcz/micetpvp/lobby/LobbyUtils.java
- src/main/java/eu/bcz/micetpvp/lobby/menu/SpectateButton.java
- src/main/java/eu/bcz/micetpvp/match/Match.java
- src/main/java/eu/bcz/micetpvp/match/MatchHandler.java
- src/main/java/eu/bcz/micetpvp/match/MatchUtils.java
- src/main/java/eu/bcz/micetpvp/match/TeamKitColorUtils.java
- src/main/java/eu/bcz/micetpvp/party/Party.java
- src/main/java/eu/bcz/micetpvp/party/PartyLang.java
- src/main/java/eu/bcz/micetpvp/party/PartyUtils.java
- src/main/java/eu/bcz/micetpvp/party/command/PartyFfaCommand.java
- src/main/java/eu/bcz/micetpvp/party/command/PartyInviteCommand.java
- src/main/java/eu/bcz/micetpvp/party/command/PartyJoinCommand.java
- src/main/java/eu/bcz/micetpvp/rematch/RematchHandler.java
- src/main/java/eu/bcz/micetpvp/scoreboard/MatchScoreGetter.java
- src/main/java/eu/bcz/micetpvp/topfight/TopFightMatchData.java
- src/main/java/eu/bcz/micetpvp/validation/MicetPvPValidation.java
- src/main/java/eu/bcz/micetpvp/match/MatchContext.java
- src/main/java/eu/bcz/micetpvp/match/MatchKind.java
- src/main/java/eu/bcz/micetpvp/match/PartyFfaSpawns.java
- src/main/java/eu/bcz/micetpvp/party/replay/PartyReplayData.java
- src/main/java/eu/bcz/micetpvp/party/replay/PartyReplayHandler.java
- src/test/java/eu/bcz/micetpvp/Micet/botduel/PartyBotReplayTest.java
- src/test/java/eu/bcz/micetpvp/match/MatchContextTest.java
- src/test/java/eu/bcz/micetpvp/match/PartyFfaSpawnsTest.java