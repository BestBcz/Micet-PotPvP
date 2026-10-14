# Tablist 分组与 1.8 实体同步验收

三列、20 行不变。第 9 行为 Online（大厅人数），第 10–13 行显示最多 12 个大厅玩家；第 14 行为 In Matches（对局及观战人数），第 15–18 行显示最多 12 个对局玩家。两组按名字排序、独立分页，每 5 秒翻页，标题右侧显示页码，空组仍显示人数 0。服务器状态中的 Online 保持全服公开真人总数。

两组名单本人绿色、其他人白色，不加粗，排队 [Kit] 标记保持原颜色。参战面板己方绿、对手红；纯观战第一队浅紫、第二队青色；死亡转观战保留原阵营颜色。中间显示 VS、State、Duration，不恢复 Kit；倒计时 00:00，结束后 Duration 冻结。POT ACC、无队伍隐藏 Party/Members、有人观战才显示浅灰 Spectators 名字均保留。

活动玩家与活动观战者归入对局组；机器人排除，与机器人交战的真人正常显示。仍附属结束中对局的玩家保持对局组，离开缓存后回大厅组。自定义 Tab 启用时登录包显示容量固定 60，不修改服务器实际人数上限。

## 1.8 隐形修复

每个观看者在真实 mspigot Netty 发送管线维护每个目标的生成代号。在实体生成的同一次实际写入中先序列化 ADD_PLAYER，经过正常压缩、帧编码及加密后发送，再发送生成包。避免在拦截回调里嵌套 sendServerPacket 再次进入队列，使资料排到生成包之后。

ProtocolLib 完成回调与实际网络 ChannelPromise 都完成后才开始两 tick 清理。mspigot 普通发包使用 void promise，相关包换为可以挂完成监听的 promise。自动原生 REMOVE_PLAYER 统一延迟；定时任务及已经进入网络队列的旧清理包都重新核对代号，无法删除新一轮生成资料。隐藏、退出、换世界使旧任务失效，并清理遗留的原生名单资料。

已核对用户修改版 ProtocolLib 3.7.0 源码，提交 6d83793：
https://github.com/BestBcz/ProtocolLib3.7.0-for-1.7.10
其 SpigotPacketInjector.packetQueued 调用发送监听，不自动分派 marker 的 post listener。本插件从实际网络写入完成桥接自己的 ProtocolLib 完成回调，无需修改 ProtocolLib。正常提供 post 回调的路径也兼容；回调重复执行不会重复清理。

所有模式的 1.8 观看者在倒计时可见性恢复后、正式开始及两 tick 后执行实体重建；机器人仍可作为目标，观战者也纳入观看者。保留死亡、世界、可见性和当前对局检查，以及旧 CAVEUHC 对 1.7 的修复。

## 自动验证

已完成 mvn verify：140 项测试及 2 项打包检查通过。覆盖两种协议的实际序列化、60 槽位、分组分页、加入/退出、排队标记、名单和配色切换、State/Duration，以及 mspigot 原生 NetworkManager、Netty PacketEncoder 和 ProtocolLib NetworkProcessor 完成分派。网络测试覆盖延迟传输、void promise、重新生成、旧清理包已排队、自动原生删除、隐藏、换世界、退出、连续生成和旧版不自动分派 post 的路径；解码每个生成包时检查对应 UUID 的资料已存在。

测试使用仓库 lib/mspigot.jar 与 lib/ProtocolLib.jar；修改版 3.7 的接口和注入路径已核对源码，并测试对应兼容路径。这不代表已登录 micet.cc 或完成真实客户端验收。

## 用户服务器验收

1. 替换 target/MicetPvP-3.1.jar 后完整关闭并重启，清除旧 qLib 拦截器和旧名单条目。
2. 原版 1.8.9 的 A 先进入，B 后进入；交换顺序，再用 1.7 重复。名单应及时出现新玩家，退出后及时消失。
3. 检查两组人数、本人绿/其他白、[Kit] 标记；每组超过 12 人时独立翻页，1.7 联系方式和 1.8 页脚正常。
4. 进入普通对局、机器人对局、活动和观战，退出回大厅，名单不重复、不漏人。
5. 1.8.9 首次开局双方立即可见、可攻击；连续匹配、死亡恢复和观战切换也正常。通过条件不依赖死亡后才恢复模型。修改客户端重复本项。
6. 纯观战检查浅紫/青色，死亡转观战检查绿/红；检查 State、Duration 及结束冻结。
7. 检查 POT ACC、Party/Members 条件显示，以及 Spectators 条件显示和浅灰名字。
8. 如仍复现，将服务器配置 Tablist.DebugEntitySync 设为 true 并重启，保存问题时段 [TabEntitySync] 日志。日志包含 viewer/target UUID、generation 及资料、生成、删除、重建顺序。默认关闭，验收后关闭。
