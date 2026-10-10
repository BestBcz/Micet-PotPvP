# 胜场计数与 bot 统计过滤

`matches` 保存真人对局的累计总胜场。每名获胜玩家只有一条文档：`_id` 为 UUID 字符串，`wins` 为 BSON 64 位整数。排位、多人、FFA 和有胜方的投降都计入；平局、无胜方和任一参赛者为已确认 bot 的整场对局不计入。

Redis 的 `revilspvp:rankedMatchQualification:<UUID>` 单独保存真人非排位 1v1 胜场，仍以 10 胜作为排位门槛。总胜场包含更多类型，不能用于重建资格计数。Redis 资格数据应使用 Redis 自身的持久化和备份保存。

## 首次上线

1. 先停止使用同一个 MongoDB 数据库的所有旧版本插件实例，再启动新版。
2. 新版在工作线程中将原 `matches` 保留为 `matchesLegacy_v1`，按已登记 bot UUID 排除 bot 对局，并分别重算总胜场和资格胜场。
3. 新 `matches` 写入总胜场；Redis 旧资格计数被重算值覆盖，没有有效资格胜场的旧计数归零，已确认 bot 的资格 key 删除。旧的人工设置也会被替代。
4. 删除已确认 bot 的 `playerStatistics` 文档，真人已有累计数据保留。正常统计也不再加载、保存 bot 资料，或计入 bot 对局的胜败、击杀及死亡。
5. 迁移完成并刷新在线资格缓存后才开放新对局。阶段和统计报告保存于 `micetPvPMigrations` 的 `matches-win-counters-v1` 文档。

迁移完成标记防止后续启动覆盖新胜场。未完成的迁移从原始备份重新计算，以绝对值写入，避免中断后重复累计。查询或存储失败会记录日志并每 30 秒重试；迁移锁租期为 5 分钟，异常退出后可在租期结束后恢复。格式损坏的旧比赛保留在备份并计入迁移报告。

身份依据为现有 AquaCore 登记接口和比赛上下文。用户名形似 bot 不构成删除依据；未登记的历史 bot 无法可靠识别。`matchesLegacy_v1` 不会由本次迁移删除。

## 已完成迁移后清理旧 bot

初次迁移仅排除身份登记库能够确认的 bot。登记协议上线前生成、未登记的 bot 会留下统计文档；首次迁移完成标记会使后续启动跳过原重算。不要删除 `matches-win-counters-v1` 完成标记来修复，否则重新计算旧档案会覆盖迁移后新增的真人胜场。

新版在每次启动初始化时重新检查 `matches`、`playerStatistics` 和 Redis 资格 key 中的 UUID，清理现已登记的 bot。初始化完成前暂停新对局；失败每 30 秒重试。该清理不需要清除首次迁移标记。

对于 AquaCore 档案已经删除、未登记的历史 bot，使用插件自己的文件名单：

```text
/botstats audit
/botstats show <审计编号> 1
/botstats apply <审计编号>
```

`audit` 从 `playerStatistics.lastUsername` 与 `matchesLegacy_v1` 的参赛者赛后快照读取名字和 UUID，生成服务器本地 CSV 完整名单和 JSONL 删除计划。JSONL 只保存候选信息与原记录的内容指纹，不复制统计原档。只考虑参赛者，不将旁观者当作 bot；同一 UUID 曾使用普通名字的冲突账号跳过。审核名单确认整批为 bot 后执行 `apply`，一次处理全部候选，不需要逐个账号确认。`show` 每页 20 条；完整名单路径会在命令输出中显示。

补全后的历史候选规则包含 `BOT_BUILDUHCFR5`（`BOT_ + kit + 3 位大小写字母或数字`）、`NOMISPLACEkVE`（`kit + 3 位大小写字母或数字`）、4/6 位大写令牌以及 `_NLTXHR`（`_ + 6 位大写令牌`）。实时登录仍严格核验当前请求令牌，不按历史名称模式授权。历史候选包含当前 kit 和默认 `BUILDUHC`、`NOMISPLACE`、`NODEBUFF`；其他已移除的 kit 可在 MicetPvP `config.yml` 的 `BotStatistics.LegacyKitIds` 中补充。真人候选的 UUID 可加入 `BotStatistics.AuditExcludedUuids`，重启使配置生效后重新生成名单。

清理按 UUID 直接删除 bot 的 `matches` 和 `playerStatistics` 文档，并删除其 Redis 排位资格 key。随后清理 `matchesLegacy_v1` 中包含这些已审核 bot 的旧比赛明细，真人间的旧比赛保留。不生成本地原档备份，也不创建备份目录。先核对两份当前统计与审计内容指纹，再记录删除进度，按精确快照删除；审计后发生变化或仍在线的账号跳过。停止同数据库旧版实例，并在候选账号离线时执行。

失败可再次 `apply` 同一编号，依靠删除前已写入的临时进度恢复，不依赖备份文件；不会反复扣真人胜场。清理完成后删除临时候选名单和逐账号进度，仅保留汇总结果。不会新建数据库备份集合、登记历史 UUID 或建立持续查询的旧 bot 名单。新的 bot 继续由现有身份校验与比赛上下文过滤，统计登录、退出和定时保存也不写入 bot 档案。

已由现有协议确认的残留 bot 可直接 `/botstats cleanup`，也会在启动时直接清理，不备份原档。所有 `botstats` 命令支持控制台且需要 op 权限。

真人当前累计胜场、排位资格和旧累计统计保持原值；此次清理 bot 账号资料及相关旧比赛明细，不回扣此前已累计的真人 bot 对局胜场。`matchesLegacy_v1` 中的真人比赛保留；`matchHistory` 仍按原功能约定保存真人参与的历史快照并自动过期，本次命令不会清空历史集合。

`/rmqRead`、`/rmqSet` 保留；`/rmqImport` 提示旧明细导入已停用，避免错误导入总胜场或重复累计。

## 历史快照

`matchHistory.payload` 新增 `mapName` 和可为空的 `eloChange`。后者保存胜方、败方各自的 `Old`、`Gain` 和 `New` 数值，多人排位保存队伍 Elo。快照在 Elo 结算后采集。

旧历史记录缺少这些字段时仍能读取，不回填。界面保持原样，仍保留 7 天、每位玩家最近 27 场；真人仍可查看 bot 对局的历史快照。
