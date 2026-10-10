# 三端 bot 存储与认证

本次同步更新 AquaCore、MicetPvP、MineralBot-Velocity。共享规则来自 MineralBot 仓库的
`gg.mineral:bot-identity-contract:1.0.0`，兼容 Java 8；三个插件各自打包，不需要第四个插件。

## 身份与开局

专用随机 UUID 是存储分类依据，认证前、退出或重启后仍能识别；名字形似 bot 的真人正常保存。
Micet 独立验证签名、时效、服务器、发起者、token 和确切 UUID，登录必须匹配签名请求。
启动重试只能替换尚未开始登录的绑定。Aqua 注册、胜场迁移和清理状态不再阻止 bot 开局。

保留 Micet `BotIdentity.SecretFile` 和 MineralBot 原有 `bungeeguard-secret-file` 配置名，
两者读取相同密钥；相对路径分别基于实际插件数据目录，修改后重启相应进程。
本次不添加 BungeeGuard，旧配置名与握手属性保留兼容，日志改为描述 Bungee 转发和签名准入。
文件读取成功不代表密钥一定相同，错误签名、过期请求仍拒绝连接。

## 存储

Aqua 的 Mongo、FLAT_FILE、Redis；Micet 的统计、胜场、资格、设置、偏好、装备、ELO、
名称缓存和重置令牌都拦截 bot 写入。异步实际保存时再次检查，避免延迟任务重新创建记录。
排行榜与受管理标签快照也排除 bot。

含 bot 的比赛不累计任何参与者的胜败、击杀、死亡、胜场、资格或 ELO。历史只留有界内存，
沿用 7 天、每名真人最近 27 场、缓存总量 512 条；结算与再次对战可用，重启后消失。
它们不进入写入重试或停服刷盘；真人自身的偏好等独立个人数据仍正常保存。

## 联合清理

```
/aqua botdata audit
/aqua botdata show <id> [page]
/aqua botdata apply <id>
```

Micet `/botstats audit|show|apply` 转发到同一服务；`/botstats cleanup` 生成审核名单。
既有 Micet JSONL、Aqua v1 批次保持原删除范围，要处理新增项必须重新 audit。
新批次合并两边 kit、排除名单与证据，覆盖 Aqua 当前存储模式的资料及缓存，以及 Micet
个人资料、资格、名称缓存、重置令牌、含已审核 bot 的 ELO 与比赛档案。
仅名字形似 bot 的记录必须人工审核；冲突、非默认 Aqua 真人资料、在线或变化的记录跳过。
任一参与插件不可用不能报告成功。

按精确指纹与原始快照删除，协调本地写入锁并冻结已审核 UUID 的后续写入。
一边成功、另一边失败时 apply 同一 id 继续。计划只存选择器、指纹及证据，不备份原档；
完成后移除临时候选和进度，只留汇总。全部完成且无冲突、排除或跳过时退役旧辅助集合。
不回扣真人既有累计统计，也不重置胜场迁移标记。

## 构建与验收

在 MineralBot 执行 `./gradlew :bot-identity-contract:test :bot-identity-contract:publishToMavenLocal`，
再构建 AquaCore，将未重定位的编译 API jar 更新到 Micet `lib/AquaCore-NonObf.jar`，
最后构建 Micet 和 MineralBot 部署 jar。三端使用相同 Maven 本地仓库及契约版本。

先停用共享数据库的旧版实例，再同步部署。明确发起 bot 请求，验收入服、开局、结算、
重赛、取消、掉线和停服；核对所有目标存储无新增 bot 数据。
存储不可用的开局验收在已正常启动的测试服上进行，不承诺插件冷启动无需游戏配置数据库。
本地自动测试不能替代实际服务端生命周期验收。
