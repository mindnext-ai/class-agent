# Class Agent · P0 修复与学习闭环验收

2027-01-01 ｜ 修复候选源码 ｜ 基线 `026f653dbb8f5e60c600054951b93be6a311d36a`

**当前判定为可开始真机测试，暂不直接上线。** 11 个 P0 均有对应回归。指定的 40 个 Android JVM 测试和 3 个后端接口集成测试均通过，无失败或跳过。另跑全套，Android slimDebug 107 项通过，后端 55 项通过、1 项因缺少离线 ASR 模型跳过。已生成并验证调试签名的精简版 APK。未改动远端仓库或生产数据。这份记录随源码保存在 `docs/P0-and-learning-loop.md`。

## 1　如何使用

本次构建的 ClassAgent-slim-debug.apk 标识为 com.classagent.app，版本为 0.6.0-slim，最低 Android 8.0。支持 arm64-v8a 和 x86_64。调试签名通过 apksigner 验证，zipalign 对齐检查通过。没有在手机上安装或启动。未验证默认服务器及其接口版本。请使用测试数据和兼容的后端。

本次 APK 的 SHA-256 为 `9d1202c1f850da99fb56931d2185de97f6f4bb64d13967149bef1e756d4914e8`。不同电脑使用自己的调试密钥重打包时，签名与校验值会改变。若已有同包名应用且签名不同，请先保护旧数据，不要直接卸载原版。

在本次 Windows 源码包中，解压后双击根目录 ClassAgent-Build.cmd 可运行项目级构建。需要 Python 3.12 及联网环境，首次运行需阅读 Android SDK 许可。工具安装在与 class-agent 同级的 .tools，结果保存在 build-results，主日志为 ClassAgent-build.log。该入口只运行指定 43 个用例。全套回归命令见第 4 节。

此前的补丁针对第一轮代码整改。本次源码包另含经过修正的本机构建脚本和手动 CI 工作流。源码包为改后代码，不含 Git 历史、密钥、离线模型或外置 AAR。补丁相对审查时的原始快照生成，在对应 Git 仓库根目录运行下列命令。如果当前分支已有其他修改，先在同一基线的独立工作树验证合并结果。

```sh
git apply --check ClassAgent-Fixes.patch
git apply ClassAgent-Fixes.patch
git diff --check
```

**升级顺序不可颠倒。** 先停写并备份旧容器中 `/srv/class-agent/data` 和 PostgreSQL，保留只读副本。在隔离环境把旧库迁移至 `ragdata` 并核对完整性和普通账号样本，再统一升级 API 和客户端。新卷不会自动继承已删除容器的写层。详细步骤见 `server/UPGRADE-P0.md`。旧 JWT 全部失效，共享演示登录返回 410。无法证明归属的旧共享资料不得分配给单个学生。新访客凭据只随本机安装保留，卸载、清存储和换机都不能找回访客身份。使用测试账号验证回滚，不要对生产卷做破坏性重建。

## 2　11 个 P0 与回归测试

下表 Android 实现和测试分别以 `android-app/app/src/main/java/com/classagent/app/` 和 `android-app/app/src/test/java/com/classagent/app/` 为根。路径中的类名与源文件同名。ASR 两个变体目录为 `src/offline` 和 `src/slim`。后端路径从仓库根计算。

| 编号 | 已改实现和检查点 | 对应回归与实际状态 |
|---|---|---|
| P0-01 共享云身份 | `data/InstallationIdentity.kt`、`data/ClassAgentApiClient.kt` 按安装和后端隔离随机凭据，认证失败停止发送。 `server/app/api/v1/auth.py`、`server/app/core/security.py` 关闭共享入口并切换会话版本。 | `data/InstallationIdentityTest.kt` 的 p001 两项通过。 `server/tests/test_rag_recovery.py` 同键异主隔离通过。 `server/tests/test_installation_sessions.py` 两个真实路由用例通过。 |
| P0-02 第二节覆盖原音 | `RecordingForegroundService.kt`、`asr/RecordingFiles.kt` 每节独立目录及会话元数据。写入器关闭后修复中断文件，档案提交后才确认。 `ui/RecordingSessionHost.kt` 关联课程、原音和片段。 | `asr/RecordingFilesTest.kt` 中 p0_02 三项通过，覆盖连续录两节、修复中断、空录音不复用旧文件。 |
| P0-03 静默裁掉历史 | `data/AgentLocalStore.kt` 取消持久化截断并保留录音归属、复测轮次和审计字段。 | `data/AgentLocalStoreRegressionTest.kt` 的 p003 用例通过，往返 61 道错题、81 条复习、51 条日志。 |
| P0-04 损坏后被空白覆盖 | `data/StateFiles.kt` 暂存、同步、原子替换，先验证新旧快照并保留备份。 `data/AgentLocalStore.kt` 校验版本及嵌套类型。 `ui/StateRecovery.kt` 阻断错误启动，用户明确恢复时隔离损坏文件。 | 同文件 p004 五项通过，含旧格式迁移、未知版本、主档坏、写入失败、首次写入中断及 7 种结构损坏。 |
| P0-05 撤销日程误删课程 | `ui/CourseEdits.kt`、`ui/RecordingSessionHost.kt` 仅撤销仍与原版本一致的主时段，保留课程、附加时段及后来新增资料。 | `ui/CourseEditsRegressionTest.kt` 的 p005 两项通过，覆盖重启、修改后冲突和旧日志。 |
| P0-06 连续编辑互相覆盖 | `ui/CoursesTabView.kt`、`ui/ScheduleTabView.kt` 和 `ui/CourseEdits.kt` 提交前按 ID 取最新课程，只合并本次编辑字段。 | 同文件 p006 两项通过，覆盖同帧连点、Agent 同步写入和课程删除。 |
| P0-07 长课大块分配 | `asr/RecordingFiles.kt` 中 PcmWindows 以 25 秒为上限读取 PCM，保存分段进度。两套 `asr/OfflineZhAsrEngine.kt` 和云端调用按窗处理。 | `asr/RecordingFilesTest.kt` 中 p0_07 三项通过，覆盖长录音尾窗、失败续转、静音与取消。窗口上限仅约束 PCM，模型和 UI 峰值需实测。 |
| P0-08 麦克风失管 | `asr/CaptureLoop.kt`、`asr/QuickVoiceRecorder.kt`、`RecordingForegroundService.kt` 处理启动异常、负读、互斥和退出清理。 | `asr/CaptureLoopTest.kt` 三项通过，覆盖启动失败、负值读取、读中退出与再申请。 |
| P0-09 替换中断丢旧索引 | `server/app/services/rag_store.py` 和 `server/app/api/v1/rag.py` 将主表、全文索引及修订号放入同一事务，拒绝迟到快照。 | `server/tests/test_rag_recovery.py` 三项 p0_09 通过，含第二条插入故障、乱序和错误目标。 `data/InstallationIdentityTest.kt` 的 p009 重启序号通过。 |
| P0-10 容器重建丢索引 | `server/docker-compose.yml` 持久化整个 SQLite 目录和伴随文件。 | 同后端文件两项 p0_10 通过，覆盖卷配置和同目录数据库重开。尚未实际重建容器。 |
| P0-11 误删同账号其他前缀 | `server/app/services/rag_store.py` 用字面前缀比较，不把用户前缀解释为通配表达式。 | 同后端文件 p0_11 通过，涵盖百分号、下划线、Unicode 和大小写。 |

## 3　五层闭环现在怎样工作

| 层 | 生产路径 | 验收依据 |
|---|---|---|
| 感知 | `ui/RecordingSessionHost.kt` 将真实转写及会话交给 `agent/runtime/AgentRecordingPipeline.kt`。 `agent/perception/AgentSqliteStore.kt` 保存录音、答题和时钟事件。空转写不产生学习成果。 | 两次重连仅处理一个会话。SQLite 已写入成绩但工作区未提交时，超过两小时再交同一答案仍使用第一次的绝对分数。 |
| 决策 | `agent/decision/AgentPlanner.kt` 根据录音、作业证据、积压量、答题表现和到期日决定动作。到期复测按时间和掌握度排序，每次最多三张并受当天剩余额度限制。 | 离线可自行组织本地步骤。开启“云端索引与规划”后，`server/app/api/v1/chat.py` 的鉴权规划接口和 `server/app/services/learning_contracts.py` 限制模型只能提出候选计划，设备绑定课程、参数与证据。越权、无效或不可用时回到本地。 |
| 执行 | `agent/trust/AgentTrustModels.kt` 的 executeStep 经过门控、预算、验证器和 `agent/execution/AgentToolRegistry.kt`。工作区适配器写入原文笔记、待办、题卡和复测队列并回读。 | 同一轮不重复出题。可恢复的失败延后 30 秒后在下一次检查重试一次。冲突停止并写日志。独立步骤分别验收，不承诺整份计划跨库原子提交。 |
| 验证 | `ui/ChatTabView.kt` 提交选项，`agent/runtime/StudyEvidence.kt` 检查题目与答案，`agent/verification/AgentVerifier.kt` 依据作答更新间隔和难度。 | 首次错题进入 1 天轮，复测答对依次进入 3、7 天轮。7 天轮成功标记完成，内部 15 表示结束。答错缩短间隔，困难时减至两项辨析。提前答对不推迟原复测。首次全对不追加复习。 |
| 信任 | `agent/runtime/StudyJournal.kt` 保存待确认、拒绝后的处理状态、预算、未交题卡和撤销凭证。 `ui/FeedTabView.kt` 展示确认与拒绝。 `agent/runtime/AgentClockScheduler.kt`、`AgentNotificationDispatcher.kt` 根据最新存档、权限、上课时段、夜间和每日三条上限控制主动提醒。 | 模型响应期间暂停，返回后无自主写入。冷启动后确认仅执行一次。撤销有版本冲突则保留用户编辑，已作答或有草稿的题卡不能被自动移除。已发通知不能撤回用户已读内容。 |

**能力边界。** 以上接通的是课堂录音、原文回忆题、作答反馈和复测这一条链。出题为原文抽取填空，掌握度是按题更新的启发式分数，尚未证明能衡量知识迁移。没有开放模型任意调用全部注册工具。手动练习若无可核验课程，仅批改，不改变掌握度。录音需要用户启动和必要授权。离线变体需要本地模型，精简版未同意云转写时只保留本机原音。云端索引与规划另行选择。超过 200 篇或单篇超过 8000 字符的同步保留旧索引，后续还需分片协议。

**后台边界。** WorkManager 可在没有 Activity 时从已提交状态重新评估提醒并记录回执，另有 30 分钟周期检查。转写续作、决策和写入题卡依靠应用运行、重连或下次打开时补处理。无法保证系统强行停止后的精确触发，也未实现全天候无人值守转写。旧版本已经截断的原音或已丢弃的历史记录无法从新代码恢复。

## 4　自动化测试记录

| 检查 | 本次结果 |
|---|---|
| Python 文件语法 | 53 个通过 AST 解析 |
| 后端检索、隔离和部署配置 | `server/tests/test_rag_recovery.py` 9/9 通过，另含课程过滤和陈旧向量检查 |
| 规划契约和答案校验 | `server/tests/test_learning_contracts.py` 5/5 通过 |
| 路由集成 | `server/tests/test_installation_sessions.py` 3/3 通过。全套 pytest 55 项通过、1 项跳过，跳过原因为未下载后端离线 ASR 模型 |
| Android JVM | 新增 40 项全部通过。包括既有用例的全套 slimDebug 测试共 107 项，全部通过。存储 6、课程编辑 4、安装身份和答案校验 4、录音文件 6、采集 3、时钟 5、学习闭环 12。另更新既有 LearningLoopEngineTest、AgentRuntimeWiringTest |
| Android 构建 | 本地使用 JDK 17.0.21.1、Gradle 9.5.0、SDK 37.0、Build Tools 36.0.0 编译及构建 slimDebug 成功。未运行 ktlint、离线变体、混淆版和设备测试 |
| 生产路径静态检查 | 29 条源码连接断言通过，只检查调用和顺序，不能代替运行测试。CI 现支持手动触发，保留 lint、构建和测试，尝试归档测试报告。没有远端运行结果 |

其中 `agent/StudyLoopRegressionTest.kt` 12 项覆盖错误反馈、重复提交、持久确认、静音及否定句、模型响应中暂停、受约束计划、跨日预算、跨重启撤销、无效答案、草稿恢复、跨库中断、复测优先级和手动重练。 `agent/ClockDeliveryRegressionTest.kt` 5 项覆盖跨周排期、相对日期、抑制、轮次去重及失败上限。

### 在完整开发环境复跑

在 `server/` 的独立 Python 3.12 环境中执行，测试环境配置参考 `.github/workflows/ci.yml`，仅用隔离数据和测试密钥。

```sh
python -m pip install -e ".[dev]"
python -m pytest -q tests/test_rag_recovery.py tests/test_learning_contracts.py tests/test_installation_sessions.py
python -m pytest -q --cov=app --cov-report=term-missing
```

在 `android-app/` 配置 JDK 17、Android SDK 和 Gradle 依赖后执行。Windows 用 `gradlew.bat` 替换 `./gradlew`。第二行另需项目对应的 sherpa-onnx 2.0.4 AAR 和 Paraformer-zh 模型。

```sh
./gradlew --continue :app:testSlimDebugUnitTest :app:assembleSlimDebug ktlintCheck --console=plain
./gradlew :app:testOfflineDebugUnitTest :app:assembleOfflineDebug --console=plain
```

## 5　需实机验证，全部待测

使用独立测试安装和合成课程资料。每个用例至少记录机型、系统、构建变体、操作时间、实际结果以及脱敏日志。优先覆盖一台低内存机、一台 Android 13 或更新设备和一台限制后台的厂商设备。

| 编号 | 操作 | 通过条件 |
|---|---|---|
| D01 | 两部手机接同一测试后端，同名课程，A 上传唯一短语，B 搜索后再冷启动 A | B 不命中，A 能搜回，切换后端不复用凭据 |
| D02 | 连录两节不同课程，中途来电、锁屏、进程回收后再打开 | 两份原音可分别回放，时间片定位正确，损坏尾段无错课，恢复不重复记笔记 |
| D03 | 导入超过旧上限的错题、复习及日志，重启，再模拟磁盘不足和损坏测试副本 | 数量和 ID 一致。写失败可见，坏档不被默认状态覆盖，手动恢复可读备份 |
| D04 | 同页连改时段、待办和笔记，期间让 Agent 添加任务，再撤销旧日程 | 新编辑保留，已更改的时段拒绝旧撤销，课程资料和额外时段完整 |
| D05 | 45、90、120 分钟各录一节，含长静音、最后不足 25 秒的语句、断网和恢复 | 记录峰值 Java 堆、原生内存、温升、耗电和上传量。没有整段 PCM 分配、崩溃、重复转写或漏尾。核对分窗边界识别质量 |
| D06 | 快捷语音快速开关、与课堂录音竞争、撤回权限、切后台、蓝牙断开 | 麦克风可再次申请，无持续占用、空转、错用上一节文件或异常退出 |
| D07 | 到期前划掉应用、系统回收、重启、Doze、强行停止后重新打开，分别观察 | 区分系统回收和强停。记录实际延迟。重启后核对同一轮回执、补偿和去重，无逾期预习提醒 |
| D08 | 安静、标准、放手三档，夜间、课中、拒绝通知、同日第四条和模型返回前暂停 | 被抑制的通知不显示且有原因。待确认动作拒绝后重启不再执行，不把拒权记作成功 |
| D09 | 真实课堂原文生成题卡，选一题后退出再开。首次答错，按测试排期答对再答错 | 草稿恢复，分数只变一次，复测走 1→3→1 天，能查到课程、依据、日志与下一轮。修改过的笔记不被旧撤销删除 |
| D10 | 分别安装 slim、offline，拒绝云转写、切换域名、离线录音、恢复网络，最后用混淆构建重复 | 未授权音频不出机，跨域不续传。离线模型能加载，云端失败时原音和进度可恢复，Release 版序列化及 Worker 可用 |

## 6　需预发布环境验证，独立于真机

- 在备份副本上演练旧 API 下线、索引迁移、容器重建和回滚。检查 SQLite integrity_check、全文搜索、普通账号课程数及转写，保留旧共享库隔离。
- 使用独立预发布服务复核鉴权路由、过期令牌、双安装隔离、同一用户乱序替换、同名多用户检索，以及云端模型超时和非法计划回退。当前本地检索测试不代表真实 BGE 服务或模型效果。
- 发布前确认 CI 通过、两种变体完成设备验收、迁移可回滚。若任一数据完整性用例失败，停止发布并保留原始副本。
