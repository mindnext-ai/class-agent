# Class Agent — 面向大学生的学习 Personal Agent

第二十届全国大学生软件创新大赛（AI 赋能学习生产力）参赛工程。采用匿名化包名与工程标识（`com.classagent.app` / `class_agent`），不含学校与个人识别信息。

> 详细技术架构、数据库 Schema、REST/WS 协议与三周排期见 [architecture-and-mvp-design.md](docs/architecture-and-mvp-design.md)。

## 开发进展与更新日志（只增不减，最新在前）

> 本 README 遵循「只增不减，最新的在前，旧的在后」原则，所有后续更新均在最上方追加。

### 2026-12-31（续十八）· 原文溯源播放器全面升级为 PrismalAGSL 原生液态玻璃组件

- **组件升级 ([AudioEvidencePlayerSheet.kt](android-app/app/src/main/java/com/classagent/app/ui/AudioEvidencePlayerSheet.kt))**：
  - 将原原生 Material 3 `Slider` 替换为 **`PrismalGlassSlider`**（液态玻璃胶囊滑块 + 触感反馈）；
  - 将静态时间点标签替换为 **`PrismalSegmentedControl`**（液态玻璃滑动分段胶囊切换 `12:08 / 23:41 / 33:30 / 42:18`）；
  - 将关闭 `×`、`-10s`、`播放/暂停`、`+10s` 与底部「围绕 `[MM:SS]` 追问小研」全部升级为 **`PrismalGlassButton`**（带 Q 弹按压抬升与高光折射描边），并清理了 `TextToSpeech` 冗余安全调用编译警告。
- **构建与实机复验**：`assembleSlimDebug testSlimDebugUnitTest` 零警告通过（20/20）；`emulator-5554` 浅/深色双模式截图实测确认液态玻璃滑块、分段胶囊与控制按钮折射清晰、零裁切、`logcat` 0 崩溃。

### 2026-12-31（续十七）· 落地三大核心 Personal Agent 闭环：原文溯源跳听录音、遗忘曲线 1/3/7 天复习队列、主动动作审计与一键撤销

- **1. 原文溯源跳回录音时间点 ([AudioEvidencePlayerSheet.kt](android-app/app/src/main/java/com/classagent/app/ui/AudioEvidencePlayerSheet.kt)、[AgentModels.kt](android-app/app/src/main/java/com/classagent/app/ui/AgentModels.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - AI 回答气泡下方自动识别并展示可点击 **`▷ 跳听录音 MM:SS · 课程名`** 溯源胶囊（过滤 `晚上 20:00` / `23:59` 等钟表时刻误匹配，按词频加权并优先「重点/核心/作业」片段，确保提问「递归」精确命中 `[23:41]`）；
  - 点击胶囊或作业提醒「回听原句」弹出 Muse 浅/深色统一应用内 **`AudioEvidencePlayerSheet`**（含 `BackHandler`、自动隐藏底栏与底模糊），支持本地音频 `MediaPlayer.seekTo` 与示例档案中文 `TextToSpeech` 同步回放、时间轴进度拖动、快捷时间点切换、`-10s / +10s`、`LazyColumn` 自动滚动高亮当前逐字稿，以及一键「围绕 `[MM:SS]` 追问小研」。
- **2. 遗忘曲线复习闭环 1天 → 3天 → 7天 ([FeedTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/FeedTabView.kt)、[AgentModels.kt](android-app/app/src/main/java/com/classagent/app/ui/AgentModels.kt)、[AgentLocalStore.kt](android-app/app/src/main/java/com/classagent/app/data/AgentLocalStore.kt))**：
  - 每次结束课堂录音自动在对话流生成 **3 道课后巩固题**（`QuizCard`）；答错的题目自动按 **`1天轮 → 3天轮 → 7天轮 → 已巩固`** 排入持久化 `reviewQueue`；
  - 「动态」页新增「遗忘曲线」筛选与量化留存看板（`待复习` / `已巩固` / `7日留存率` 实时重算 + 进度条），勾选 Muse 风格复选框即可推进复习轮次并同步提升留存率，支持一键「重练」直跳对话答题。
- **3. 主动动作审计日志与真·一键撤销 ([FeedTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/FeedTabView.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 扩展 `ActionLogItem` 记录 `actionType`、`targetCourseId`、`targetItemId` 与时间戳，实现 `undoActionLog()` 真实回滚（支持回滚自动建待办 `add_todo`、新增日程 `add_schedule`、排入遗忘曲线 `enqueue_review`、生成课后小测 `generate_quiz`）；
  - 「动态」页新增「小研动作」筛选与「小研做了什么 · 审计与撤销」卡片，状态与生效计数实时刷新并弹出液态玻璃反馈 Toast。
- **测试与实机复验**：新增 [LearningLoopEngineTest.kt](android-app/app/src/test/java/com/classagent/app/LearningLoopEngineTest.kt)（7 项用例），`assembleSlimDebug testSlimDebugUnitTest` 全部通过（20/20，含 `DesignSpecAuditTest`）；在 `emulator-5554` 浅/深色模式下实测通过自动滚动 `[42:18]`、跳转 `[23:41]`、云端追问生成 **`▷ 跳听录音 23:41 · 数据结构`** 胶囊、勾选推进 `3天轮 → 7天轮`（留存率 `62% → 68%`）及一键撤销（`2 条生效 → 1 条生效`），`logcat` 应用层 0 崩溃。

### 2026-12-31（续十六）· 升级 5-Tab 底栏（对话 / 课程表 / 课程 / 资料 / 动态），原「我的」收归侧边栏全屏设置页

- **底栏与导航重构 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt)、[SideDrawerOverlay.kt](android-app/app/src/main/java/com/classagent/app/ui/SideDrawerOverlay.kt))**：
  - 底栏升级为 5 个高频 Tab：**对话 · 课程表 · 课程 · 资料 · 动态**（`horizontal = 14dp`，`19dp` 图标，`11sp` 标签，浅/深色液态玻璃折射均零换行零截断）；
  - 原「我的」隐藏出底栏，收归侧边栏左下角 `⚙` 设置按钮、「更多 → 灵魂与记忆设置」及顶部模式弹层，作为带 `← 返回` 液态玻璃按钮与 `BackHandler` 的全屏设置覆盖页打开（自动隐藏底栏与底模糊）。
- **新增 Tab 3「资料」([LibraryTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/LibraryTabView.kt))**：
  - 对齐 Muse `文件 | 影音内容` 双段胶囊，跨课程聚合全部笔记文档（`MD` 角标 + 一键「问小研」）与课堂录音档案（麦克风角标 + 待办联动），支持按课程筛选与右上角 `+ 新增` 录入资料（自动同步云端 RAG）。
- **新增 Tab 4「动态」([FeedTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/FeedTabView.kt))**：
  - 融合 Muse `动态` 与 `小研点子` 样式，包含顶部定制提示条、分类筛选（全部 / 小研点子 / 复习提醒 / 学科前沿），自动联动在修课程薄弱知识点与错题本，每条支持「收藏」与一键「讨论」（带课程上下文直跳主对话），并含“确认前不会改动”信任提示；修复薄弱点摘要末尾重复句号 `。。`。
- **构建与实机双模式复验**：`assembleSlimDebug testSlimDebugUnitTest` 通过，`logcat` 应用层 0 崩溃；逐张实测 `v14_drawer_5tabs.png`、`v14_settings_overlay_light.png`、`v14_tab3_library_light.png`、`v14_tab4_feed_light.png` 与 `v14_tab4_feed_dark.png`。

### 2026-12-31（续十五）· 全面迁移 Muse 像素采样深/浅色系，并按参考图重构「待办」与「笔记」样式

- **全局 Token 与 OLED 深色配色 ([DesignTokens.kt](android-app/app/src/main/java/com/classagent/app/ui/DesignTokens.kt)、[AmbientBackdrop.kt](android-app/app/src/main/java/com/classagent/app/ui/AmbientBackdrop.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt)、[ScheduleTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/ScheduleTabView.kt)、[SideDrawerOverlay.kt](android-app/app/src/main/java/com/classagent/app/ui/SideDrawerOverlay.kt) 及 Markdown/OpenUI/Quiz 组件)**：
  - 深色模式全面告别蓝灰底，改为采样自参考图的 **OLED 纯中性黑炭色系**：底色 `#050505`、`pageBackdrop` `#0E0E10`、卡片 `#181818`、AI 气泡 `#242424`、用户气泡 `#1C2B4A`、输入框 `#1F1F1F`、名牌 `#333436`、玻璃按钮 `#363739`、`↓` 回底按钮 `#1D2F45`；同时兼顾 `DesignSpecAuditTest` 防眩光上限与 WCAG AA 对比度（`textPrimary` `#EDEDEF`、`accent` `#2563EB` 配白字 `5.18:1`）；
  - 浅色模式校准为 `#FFFFFF` / `#F7F7F7` / `#F5F5F7`、强调蓝 `#0060C2` 与追踪绿 `#2F9C59`（保留课表参考图 8 套粉彩色块）。
- **相似页面直接对齐 Muse 样式 ([CoursesTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/CoursesTabView.kt))**：
  - `课程详情 → 待办`：对齐参考图 `目标 / 追踪`，改为 `• 追踪中（n） +`（绿点 `#2F9C59`）与 `• 已完成（n）`（蓝点 `#0060C2`）分组清单、圆角方形复选框、可折叠新建表单；
  - `课程详情 → 笔记`：对齐参考图 `文件 | 影音内容`，新增双段胶囊切换 `课程笔记 | 课堂录音`（`MD` 文件角标与麦克风录音角标、清爽分割线列表）。
- **构建与实机双模式复验**：`assembleSlimDebug testSlimDebugUnitTest` 13/13 全部通过（17s），`logcat` 应用层 0 崩溃；逐张实测 `v13_chat_dark.png`、`v13_schedule_dark.png`、`v13_courses_dark.png`、`v13_mine_dark.png`、`v13_todo_muse_light.png`、`v13_notes_muse_light.png` 与 `v13_recordings_muse_light.png`。

### 2026-12-31（续十四）· 恢复对话页顶部渐进高斯模糊 (`EdgeProgressiveBlur`) 并保留头像不压字修复

- **修复 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 保留「头像抬高至 `padding(bottom = 23.dp)`、名牌 `top = 10dp, bottom = 5dp` 不压字」修复；
  - 将 `LazyColumn` 的 `top = chatTopPad` 放回 `contentPadding`（撤销生硬的水平硬裁切），并恢复 Tab 0 顶部 `EdgeProgressiveBlur`（高度 `statusTop + 120.dp`、录音态 `160.dp`，模糊半径 `20.dp`）。
- **构建与实机复验**：`assembleSlimDebug testSlimDebugUnitTest` 通过（33s），`logcat` 应用层 0 崩溃；`v12_top_blur_restored.png` 实测顶部渐进模糊顺滑自然且「小研」文字间距清晰。

### 2026-12-31（续十三）· 抬高头像避开名牌文字，并将对话流裁切在顶栏下方零遮挡

- **问题根因**：圆形头像下移过深压迫「小研 / 思考中…」名牌文字，且对话列表使用 `contentPadding.top` 而非布局 `modifier.padding(top)`，导致上滑时文字/卡片钻到顶部头像与功能按钮背后形成遮挡。
- **修复 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 将名牌胶囊内边距扩充为 `start/end = 14dp, top = 10dp, bottom = 5dp`（字号 `12sp`），头像抬高至 `padding(bottom = 23.dp)`，圆形底边仅轻触名牌顶部留白，文字完全清爽无压迫（1:1 对齐参考图）；
  - Tab 0 `LazyColumn` 改为 `modifier.padding(top = statusTop + 98.dp)`（录音态 `152.dp`），严格裁切在顶部栏下方，彻底消除滚动遮挡，并移除 Tab 0 顶部多余的 `114dp` 模糊遮罩。
- **构建与实机双模式复验**：`assembleSlimDebug testSlimDebugUnitTest` 通过（30s），`logcat` 应用层 0 崩溃；`v11_header_scrolled_light_2.png` 与 `v11_header_scrolled_dark.png` 均已确认头像与「小研」文字间距舒适、滚动卡片零钻入顶栏。

### 2026-12-31（续十二）· 丝滑帧同步流式吐字、智能自动滚动与液态玻璃 `↓` 回底按钮

- **核心升级 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - **VSync 帧同步流式吐字缓冲 (`revealJob`)**：将 SSE 突发的整段文本写入 `rawBuffer`，在每帧 `withFrameNanos` 中按积压量自适应步长平滑揭示（兼顾代理对 emoji 防撕裂），消除「一段一段蹦出来」的生硬感；
  - **流式气泡宽度锁定**：`AgentBubble` 在末尾含 `"▍"` 时直接维持全宽，消除第 26 个字时的横向宽度跳变；
  - **智能自动跟随 + 上滑即停**：由 `LaunchedEffect(isAiStreaming, userScrolledUp)` 独占流式期的 `scrollBy` 帧同步平滑跟底，修复了并发 `animateScrollToItem` 抢占 `MutatorMutex` 导致 `streamChat` 被提前 cancel 的隐藏 bug；通过 `NestedScrollConnection` 侦测到用户主动上滑（`available.y > 4f`）立即暂停自动滚动，手动滑回最底部后自动恢复；
  - **底部液态玻璃 `↓` 回底按钮**：用户上滑离开底部时在输入框 / 聚焦胶囊上方弹出 `40dp` 圆形 `PrismalGlassSurface`（`TablerIcons.ArrowDown`），点击丝滑回到对话最底部并自动隐去。
- **构建与真流式实机验证**：`assembleSlimDebug testSlimDebugUnitTest` 通过（40s），`logcat` 应用层 0 崩溃；模拟器触发真实 5 节云端 AI 流式回复（`POST /api/v1/agent/chat/stream 200 OK`），完整验证上滑出现 `↓` 按钮（`v10_arrow_on_long_reply.png`）、点击回底消失（`v10_back_to_bottom_long_reply.png`）与底部零遮挡。

### 2026-12-31（续十一）· 全面统一二级弹层与模态窗视觉语言（`PrismalGlassToggle` / 液态玻璃按钮 / 隐藏底栏与底模糊）

- **问题根因**：用户指出二级界面 `课程详情` 仍存在原生 Material 3 `Switch`、与 `我的` 页不统一的开关样式、悬浮 TabBar 未隐藏以及裸圆角矩形按钮/卡片。
- **全面修复 ([ScheduleTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/ScheduleTabView.kt)、[GlassModalOverlay.kt](android-app/app/src/main/java/com/classagent/app/ui/GlassModalOverlay.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - `课程详情` 底部弹层：移除原生 Material 3 `Switch`，统一替换为与「我的」页同款的 **`PrismalGlassToggle`**；将 `编辑`、`进入课程主页`、`本课录音` 升级为 **`PrismalGlassSurface`** 胶囊（配色收口至 `tokens.accent` / `tokens.onAccent`），容器统一为 **`ContentSurfaceCard`**；`关联频率` 行增加圆角裁切避免水波纹溢出；
  - `添加/编辑课程` 全高表单：两个分组卡片及 `删除此课程` 按钮统一替换为 **`ContentSurfaceCard`**（含圆角柔和按压反馈），右上角 `✓` 保存按钮与星期/节次选中胶囊统一为 `tokens.accent`；
  - 打开 `课程详情` 或 `添加/编辑课程` 时同步隐藏底部悬浮 TabBar **及底部 `EdgeProgressiveBlur`**（修复 `关联频率 / 每次 ▾` 被底模糊发虚的问题）；
  - `PrismalGlassModalDialog` 补齐 `BackHandler`；`存入课程` 课程列表改为 `heightIn(max = 260.dp)` 可滚动容器，防止多课程溢出；清理未使用的 `AlertDialog` / `TextButton` 导入。
- **构建与实机双模式复验**：`assembleSlimDebug testSlimDebugUnitTest` 通过（39s），`logcat` 应用层 0 崩溃；逐张实测 `v8_schedule_detail_light_sharp.png`、`v8_schedule_detail_dark_sharp.png`、`v8_schedule_edit_light.png`、`v8_schedule_edit_dark.png` 与 `v8_save_to_course_modal.png`，全部锐利清晰、风格完全统一。

### 2026-12-31（续十）· 全自动化全流程真实用户 UI 审查与 3 项交互/排版修复

- **审查覆盖（`Pixel_8_API_37` `1080×2400`，浅色 + 深色双模式）**：Tab 0（对话首页、侧边搜索抽屉、模式切换弹层、附件弹窗、课程聚焦问答流式状态）、Tab 1（5 日课表与课程详情弹层）、Tab 2（课程列表、详情 5 个子标签页、`问小研` 联动跳转）、Tab 3（我的顶部/底部及深色模式）。
- **发现并修复 3 项问题 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  1. **P0 · `聚焦：《课程名》 ×` 胶囊遮挡对话气泡（浅/深色双现）**：动态计算 `focusPillExtra`（`44dp`）与 `attachmentExtra`（`60dp`）并同步叠加到对话列表 `chatBottomPad` 与底部 `EdgeProgressiveBlur` 高度，同时将该胶囊升级为 `PrismalGlassSurface` 液态玻璃材质（`34dp` 高、圆角 `17dp`、`28dp` 关闭热区）。
  2. **P1 · 模式弹层遮挡头像下方「小研」名牌**：为 `PrismalGlassMenu` 的锚点向下偏移 `16dp` 并将宽度由 `204dp` 收敛至 `176dp`，彻底避开「小研」名牌且无文字截断。
  3. **P1 · 侧边搜索抽屉等弹层缺少系统返回键拦截**：在 `showSearchDialog`（侧边搜索抽屉）、`showModeMenu`（模式弹层）与 `showAttachMenu`（附件弹窗）补齐 `BackHandler`，修复按系统返回键直接退出 App 的问题。
- **构建与实机复验**：`assembleSlimDebug testSlimDebugUnitTest` 通过（29s），`logcat` 应用层 0 崩溃；`v7_after_drawer_back.png`、`v7_mode_popover_fixed.png`、`v7_chat_focus_fixed_light.png` 与 `v7_chat_focus_fixed_dark.png` 均已逐张实测确认无遮挡、无溢出、无闪退。

### 2026-12-31（续九）· 修复卡片点击灰色直角水波纹溢出，升级圆角柔和按压反馈

- **根因**：`CoursesTabView.kt` 中 5 处 `ContentSurfaceCard` 将 `.clickable { ... }` 挂在了外部 `modifier`（位于 `ContentSurfaceCard` 内部 `.clip(RoundedCornerShape)` 之前），导致 Material 默认深灰水波纹按未裁切矩形渲染并溢出圆角边界。
- **修复 ([DesignTokens.kt](android-app/app/src/main/java/com/classagent/app/ui/DesignTokens.kt)、[CoursesTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/CoursesTabView.kt))**：
  - 为 `ContentSurfaceCard` 新增 `onClick: (() -> Unit)? = null` 参数，禁用默认深灰水波纹，改为圆角内裁切的柔和按压反馈（`0.985f` 弹性微缩 + `surfaceElevated` 轻微变色过渡）；
  - 将 `CoursesTabView.kt` 内全部 5 处可点击卡片（错题本重练、学习周报、课程列表项、最近录音档案、课程详情录音档案）迁移至 `onClick`。
- **构建与验证**：`assembleSlimDebug testSlimDebugUnitTest` 通过（38s）；`Pixel_8_API_37` 抓拍「数据结构」卡片按住中态 `v6_card_press.png` 确认零灰色直角溢出、微缩与底色过渡自然，点击正常进入详情页 `v6_course_detail.png`，应用层 0 崩溃。

### 2026-12-31（续八）· 统一液态玻璃胶囊高度至 `44dp` 并补齐深浅色复验截图

- **液态玻璃按钮尺寸与居中对齐收口 ([ScheduleTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/ScheduleTabView.kt)、[CoursesTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/CoursesTabView.kt))**：
  - 将课表 `5天 / 7天` 胶囊高度从 `40dp` 统一提升至 `DesignTouchTargets.minTouch`（`44dp`，圆角 `22dp`），并补充 `defaultMinSize(minWidth = 44.dp)`，与右侧 `+`、`.ics` 按钮完全等高同中线；
  - 将课程页 `+ 新建课程` 胶囊高度从 `42dp` 统一提升至 `44dp`（圆角 `22dp`），与 `← 返回课程`、`问小研` 保持一致；
  - 纠正上一轮遗留问题：上一轮回复引用的深色截图 `v4_02_schedule_dark.png` 为 `.fillMaxHeight()` 修复前的旧图，本次重新构建并截取修复后的**深色 + 浅色双模式**实机截图复验。
- **构建与验证**：`assembleSlimDebug testSlimDebugUnitTest` 通过（36s）；`Pixel_8_API_37` 复验 `v5_schedule_dark.png`、`v5_schedule_light.png` 与 `v5_courses_light.png`，`5天` 与 `+ 新建课程` 均水平/垂直严格居中，应用层 0 崩溃。

### 2026-12-31（续七）· 课表精确取色、极浅网格线与功能层液态玻璃 (`PrismalGlassSurface`) 视觉统一

- **100% 参考图采样色板与极浅网格线 ([ScheduleTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/ScheduleTabView.kt))**：
  - 直接从参考课表截图采样 8 套粉彩背景/前景 HEX 色值（珊瑚 `#FDF5F3/#965249`、靛紫 `#F7F6FC/#635E94`、琥珀 `#FBF3E9/#AB6331`、天蓝 `#EEF7FD/#2C6C90`、薄荷 `#EDF7EA/#466D3E`、青灰 `#F5F9FA/#5A918E`、鼠尾草 `#F5FAF6/#567A52`、玫粉 `#FCF2F3/#8B1128`）与顶栏底色 `#F2F3F5`；
  - 网格线与分隔线淡化至 **`#F6F6F6`**（深色模式 `White 4.5%`），清爽柔和无压迫感。
- **功能层统一升级为液态玻璃 ([ScheduleTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/ScheduleTabView.kt)、[CoursesTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/CoursesTabView.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 课表 `5天 / 7天`、`+`、`.ics`、`上课中/下节` 快捷条、弹层 `×` / `✓`，以及课程页 `+ 新建课程`、`← 返回课程`、`问小研` 统一使用 `PrismalGlassSurface`（与主对话页同参数，保留 `44dp` 热区与 `.fillMaxHeight()` 垂直居中对齐；内容卡片维持实色 `ContentSurfaceCard`）；
  - **修复原生渲染递归风险**：为子树内的 `ScheduleTabView` / `CoursesTabView` 传入外层背景 `backdrop`（而非包含自身的 `contentBackdrop`），彻底消除 `libhwui.so` 自采样递归崩溃。
- **构建与验证**：`assembleSlimDebug testSlimDebugUnitTest` 通过（29s）；模拟器截图实测浅/深色课表、极浅 `#F6F6F6` 网格线、`5天` 与 `+ 新建课程` 垂直居中均准确无误（`AndroidRuntime:E` 无崩溃）。

### 2026-12-31（续六）· 对照 `design-agent.md` 全面修复 2×P0 + 5×P1 + 2×P2（智能 5/7 列课表、多时段排课、消除空白死区、深浅色双验）

- **P0 无障碍与返回路径修复 ([ScheduleTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/ScheduleTabView.kt)、[CoursesTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/CoursesTabView.kt))**：
  - 课表顶栏 `+` / `.ics`、弹层 `×` / `✓` 及 8 色选色圆点全部扩充至 `≥44dp` 热区；
  - 为 `课程详情` 底部弹层、`添加/编辑课程` 全高表单与课程详情页补齐 `BackHandler` 系统返回拦截。
- **P1 消除大面积空白与排版/增删改闭环 ([CourseWorkspaceModels.kt](android-app/app/src/main/java/com/classagent/app/ui/CourseWorkspaceModels.kt)、[AgentLocalStore.kt](android-app/app/src/main/java/com/classagent/app/data/AgentLocalStore.kt)、[ScheduleTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/ScheduleTabView.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 新增 `CourseTimeSlot` / `extraSlots` 支持一门课每周多时段排课并持久化；初始预置 **7 门课程 / 11 个色块**（覆盖周一~周五早中晚），彻底消除大片空白网格；
  - 默认智能 **5 列**（`周一`–`周五`，顶栏支持一键切换 `5天 / 7天`），列宽增加 40%，课名/教室/教师字号分别提升至 `11.5sp / 10sp / 10sp` 并移除低透明淡化（对比度 ≥4.5:1）；
  - 移除课表与课程页顶部多余的 `+40dp / +42dp` 死区留白，增加 `widthIn(max = 720.dp)` 宽屏限宽，顶栏下方整合单行「上课中 / 下节」快捷录音条；
  - 空白网格支持**点击快速加课**（自动预填星期与节次）；表单每行补齐**左侧可见语义标签**并新增红色 **「删除此课程」** 入口。
- **P2 Token 收口与模态聚焦 ([DesignTokens.kt](android-app/app/src/main/java/com/classagent/app/ui/DesignTokens.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 新增 `warning` 与 `pageBackdrop` 语义 Token，替换硬编码色值；全高添加/编辑表单打开时自动隐藏底部 TabBar。
- **构建与浅色/深色实机模拟器复验**：`assembleSlimDebug testSlimDebugUnitTest` 通过（45s）；`Pixel_8_API_37` 复验 5 张截图（含深色模式课表、系统返回键关闭弹层、空节次预填加课、课程页紧凑顶栏），**0 崩溃 / 0 遮挡 / 0 裁切**。

### 2026-12-31（续五）· 课程表按参考图全面重构（7 列粉彩合并色块 / 课程详情弹层 / 添加表单）与 3 处视觉细节修复

- **课程表 1:1 视觉重构 ([ScheduleTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/ScheduleTabView.kt)、[CourseWorkspaceModels.kt](android-app/app/src/main/java/com/classagent/app/ui/CourseWorkspaceModels.kt)、[AgentLocalStore.kt](android-app/app/src/main/java/com/classagent/app/data/AgentLocalStore.kt))**：
  - 7 列周视图（`周一`–`周日` 附真实 `MM/dd` 日期与今日高亮）、左侧 10 节次时间槽（`08:20–20:35`）、**连排节次合并为单个粉彩色块**（8 套柔和配色，自动适配深浅色模式），支持「上课中」高亮标记与 `+` / `.ics` 快捷入口；
  - 点击任意课程色块弹出 **`课程详情` 底部弹层**（支持编辑、进入课程主页、一键本课录音及「关联学习模式」开关/频率，已避让底部悬浮 TabBar 零遮挡）；
  - 点击 `+` 或「编辑」弹出 **`添加/编辑课程` 全高圆角表单**（课程背景色 8 色点选、学分、备注、星期/节次组合、周数、教室、教师，完整持久化至 `AgentLocalStore`）。
- **课程详情与思维导图细节修复 ([CoursesTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/CoursesTabView.kt))**：
  - 思维导图「缩放画布」默认 `0.68x` 自适应宽度并启用 `TransformOrigin(0f, 0.5f)` + `clipToBounds()`（移除冲突的内层 `horizontalScroll`），全部叶子节点完整可见、自由双指缩放拖拽零裁切；
  - 课程详情第 5 个子标签精简为「笔记」并收紧间距，5 个子标签同屏完整展示；导图「导出」移至卡片右上角，工具条保持单行整洁。
- **构建与真机模拟器复测**：`assembleSlimDebug`（24s）与 `testSlimDebugUnitTest`（13s）全部通过；已覆盖安装到 `Pixel_8_API_37` 模拟器并完成 6 张界面截图复测（0 崩溃、0 遮挡、0 裁切）。

### 2026-12-31（续四）· 落地 6 项高频体验升级（课表联动录音 / `Paraformer-zh` 快捷语音 / 导图画布 / 聚焦胶囊 / 重试 / 一键存入课程）

- **课表联动「正在上课」与一键录音 ([ScheduleTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/ScheduleTabView.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 实时匹配当前星期与时间段，高亮「正在上课 / 下一节课程」横幅并提供一键「本课录音」；点击自动聚焦对应课程、跳转对话页并启动录音，转写结果自动同步至 Hybrid RAG。
- **长按快捷语音统一切换为 `Paraformer-zh` ([QuickVoiceRecorder.kt](android-app/app/src/main/java/com/classagent/app/asr/QuickVoiceRecorder.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 新增 16kHz 单声道 PCM 轻量录音器，长按输入框切换聆听/结束并自动走「有端侧模型走本地、精简版走云端 `/api/v1/asr/offline/transcribe`」，替代系统默认语音识别。
- **思维导图升级 ([CoursesTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/CoursesTabView.kt))**：
  - 新增「大纲树 / 缩放画布」双视图切换（支持双指缩放、单指拖拽平移与重置视角）、「全部展开 / 全部收起」及「导出导图（Markdown 分享）」。
- **对话体验闭环 ([AgentModels.kt](android-app/app/src/main/java/com/classagent/app/ui/AgentModels.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 输入框上方新增可关闭的 `聚焦：《课程名》 ×` 胶囊；
  - 流式输出增加透明阶段提示（`正在检索课程资料…` → `已参考出处 · 生成中`），弱网兜底时气泡展示「重试」按钮；
  - AI 回复新增「存入课程」入口，弹出 `PrismalGlassModalDialog` 一键存为目标课程的**笔记 / 知识点 / 待办**并自动入库 RAG。
- **构建与测试**：`assembleSlimDebug testSlimDebugUnitTest` 全部通过（**36s**）。

### 2026-12-31（续三）· 激活云端 `BAAI/bge-m3` 真·向量混合检索与相似度阈值调优

- **双供应商实测对比（仅本地测速，密钥仅存于服务器 `.env`，绝不入库）**：
  - SiliconFlow `BAAI/bge-m3`（1024 维，与默认配置完全匹配）：相关 `0.6111` / 无关 `0.4100`（margin `0.2011`），存储减半，选为主用；
  - 智谱 `embedding-3`（2048 维，1322ms）：相关 `0.5866` / 无关 `0.3788`（margin `0.2079`），保留备用。
- **阈值调优 ([rag_store.py](server/app/services/rag_store.py))**：
  - 基于实测分布将向量余弦召回阈值由 `0.30` 上调至 **`0.48`**，过滤无关课程噪声，同时完整保留相关语义召回。
- **云端实测验证**：`rag/status` 返回 `vector_api_configured: true`、`embedded_count: 3 / 3`；语义查询「两个函数变化率之比那个定理叫什么」同时触发 **`bm25_rank: 1` + `vec_rank: 1`** 并通过 RRF 融合置顶命中 `柯西中值定理`（`score: 0.0352`）。

### 2026-12-31（续二）· 落地零负担 SQLite Hybrid RAG 索引与 L1 课程结构化上下文

- **后端 Hybrid RAG 引擎与接口 ([rag_store.py](server/app/services/rag_store.py)、[rag.py](server/app/api/v1/rag.py)、[router.py](server/app/api/v1/router.py)、[agent.py](server/app/api/v1/agent.py)、[chat.py](server/app/api/v1/chat.py))**：
  - 采用单文件 `SQLite WAL + FTS5`（内置中文二元+一元混合分词，精确命中公式与 STEM 术语）+ 可选云端 Embedding 余弦检索 + **RRF 融合重排** + **拒答阈值**（零额外守护进程、不占服务器大内存；填上 `EMBEDDING_API_KEY` 后零改代码自动升级向量混合检索）；
  - 新增 `GET /api/v1/rag/status`、`POST /api/v1/rag/upsert`、`POST /api/v1/rag/search`；替换 `/api/v1/qa/ask` 原占位桩为真实引用检索；
  - `/api/v1/agent/chat/stream` 接入 **L1 课程结构化状态直查**（进度/待办/薄弱知识点）+ **L2 Hybrid RAG 片段召回**，并在 SSE `meta` 中返回真实 `citation_label` 引用出处。
- **Android 端自动同步与出处联动 ([ClassAgentApiClient.kt](android-app/app/src/main/java/com/classagent/app/data/ClassAgentApiClient.kt)、[CourseWorkspaceModels.kt](android-app/app/src/main/java/com/classagent/app/ui/CourseWorkspaceModels.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - `courseHubs` 变化与新录音转写完成后自动增量同步至 `/api/v1/rag/upsert`；
  - 对话请求自动携带 `focused_course_name` 与 L1 课程摘要；双池模型标签同步适配 `llm_fast` 与 `llm_strong`。
- **测试与云端实测 ([test_rag.py](server/tests/test_rag.py))**：
  - 本地 `pytest tests/test_rag.py` **3/3 通过**；Android `assembleSlimDebug testSlimDebugUnitTest` **通过（46s，0 警告）**；
  - 云端已部署并实测 `rag/upsert` -> `rag/search`（命中 `《数据结构》· 笔记`）-> `agent/chat/stream`（`meta.citation_label = "《数据结构》· 笔记"`，流式返回 `739` 字符），索引库仅 **`4.0 KB`**。

### 2026-12-31（续）· 重构四栏导航（对话 / 课程表 / 课程 / 我的）与多课程工作台

- **底部四栏 TabBar 与侧边栏同步 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt)、[SideDrawerOverlay.kt](android-app/app/src/main/java/com/classagent/app/ui/SideDrawerOverlay.kt))**：
  - 底部 `PrismalGlassBottomTabs` 改为 **对话 / 课程表 / 课程 / 我的** 四栏（沿用 Tabler 图标），同步更新侧边栏、头像菜单与所有跳转索引。
- **基础周课程表 ([ScheduleTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/ScheduleTabView.kt))**：
  - 支持「周视图 / 周一~周日」切换、节次时间网格、今日高亮、`.ics` 课表导入及点击课程方块直达对应课程详情页。
- **「课堂档案」升级为多课程学习工作台 ([CourseWorkspaceModels.kt](android-app/app/src/main/java/com/classagent/app/ui/CourseWorkspaceModels.kt)、[CoursesTabView.kt](android-app/app/src/main/java/com/classagent/app/ui/CoursesTabView.kt)、[AgentLocalStore.kt](android-app/app/src/main/java/com/classagent/app/data/AgentLocalStore.kt))**：
  - 列表页支持多课程卡片（进度条、「学到哪里」、待办/知识点/待巩固/导图节点统计）、内联「新建课程」表单、保留「错题本重练」「学习周报」与「最近课堂录音档案」；
  - 课程详情页提供 **5 大子模块**：**进度**（章节勾选自动重算百分比与「当前」标签）、**待办**（新增/勾选/删除）、**知识点**（掌握度筛选、点击切换掌握度、AI 拆解、新增）、**思维导图**（可折叠交互树 + 节点提问 + 对话生成）、**档案与笔记**（课堂笔记新增 + 关联录音档案 + 随堂小测 / 费曼自测快捷入口）；
  - 全量 `courseHubs` 状态通过 `AgentLocalStore` 原子 JSON 持久化（向下兼容旧存档）。
- **构建与测试**：`assembleSlimDebug testSlimDebugUnitTest` 一次通过（**33s，0 警告**）。

### 2026-12-31 · 后端部署离线中文 ASR + Android 拆分 `slim` / `offline` 双风味并打包精简版 APK

- **云端后端部署与实测 (`server/`)**：
  - 将 `Paraformer-zh 2023-09-14 int8`（`model.int8.onnx` 232.1 MB + `tokens.txt`）、`asr_hotwords.py`（146 个高校 STEM 术语精确拼音纠错）及 `sherpa-onnx 2.0.4` 依赖部署至生产 `class-agent.service` 并重启生效；
  - 实测公网接口：`GET /api/v1/asr/offline/status` 返回 `200`（`ready: true`），`POST /api/v1/asr/offline/transcribe` 转写 5.615s 真实音频耗时 **0.569s（RTF 0.1014，约 9.9× 实时）**，常驻内存约 `651.9 MB`；`POST /api/v1/agent/chat` 返回 `200`。
- **Android 拆分双风味并接入云端 ASR 客户端 ([build.gradle.kts](android-app/app/build.gradle.kts)、[ClassAgentApiClient.kt](android-app/app/src/main/java/com/classagent/app/data/ClassAgentApiClient.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 新增 `flavorDimensions += "asr"` 拆分 `slim`（精简云端优先版）与 `offline`（端侧离线版）；将 `OfflineZhAsrEngine.kt` 与本地 `assets/asr/` 迁入 `src/offline/`，为 `src/slim/` 提供轻量桩类，`sherpa-onnx` AAR 仅通过 `offlineImplementation` 参与离线风味打包；
  - 新增 `ClassAgentApiClient.transcribeOfflineAudio()`（纯 Kotlin 封装 44 字节 WAV 头并 `multipart/form-data` 上传至 `/api/v1/asr/offline/transcribe`），录音结束后自动按「有端侧模型走本地、无端侧模型走云端」分流；
  - `versionCode = 5` / `versionName = "0.5.0-slim"`；`assembleSlimDebug testSlimDebugUnitTest` 全部通过（**57s，0 警告**），精简版 APK 体积降至 **`21.4 MB`**（ZIP 内 `sherpa-onnx`/`onnx`/`paraformer`/`tokens.txt` 条目数为 `0`）。

### 2026-12-30（续六）· Android APK 内置 100% 端侧离线中文语音识别（`sherpa-onnx 2.0.4` + `Paraformer-zh int8`）

- **端侧离线推理与术语恢复 ([OfflineZhAsrEngine.kt](android-app/app/src/main/java/com/classagent/app/asr/OfflineZhAsrEngine.kt)、[ZhStemHotwordCorrector.kt](android-app/app/src/main/java/com/classagent/app/asr/ZhStemHotwordCorrector.kt))**：
  - 接入 `sherpa-onnx-static-link-onnxruntime-2.0.4.aar`（仅保留 `arm64-v8a` + `x86_64`，静态链接 `onnxruntime`）；
  - 内置 `Paraformer-zh 2023-09-14 int8`（`model.int8.onnx` 232.1 MB + `tokens.txt` 0.07 MB，配置 `noCompress` 避免解压内存峰值；大型二进制已加入 `.gitignore` 不入库）；
  - 首次调用自动解压至 `filesDir` 并以文件路径加载，支持长音频能量 VAD 静音切分与纯 Kotlin 高校 STEM 术语精确同音纠错（断网/飞行模式可用）。
- **真机录音采集与自动转写联动 ([RecordingForegroundService.kt](android-app/app/src/main/java/com/classagent/app/RecordingForegroundService.kt)、[RecordingMarkerBus.kt](android-app/app/src/main/java/com/classagent/app/RecordingMarkerBus.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 前台录音服务新增 16kHz 16-bit 单声道 `AudioRecord` PCM 采集（安全落盘至 `cacheDir/last_classroom_recording.pcm`）；
  - 结束录音后自动在 `Dispatchers.IO` 调用 `OfflineZhAsrEngine.transcribePcmFile()`，将转写结果、时长、耗时与 RTF 直接展示在对话流中。
- **构建与测试 ([build.gradle.kts](android-app/app/build.gradle.kts)、[ZhStemHotwordCorrectorTest.kt](android-app/app/src/test/java/com/classagent/app/asr/ZhStemHotwordCorrectorTest.kt))**：
  - `versionCode = 4` / `versionName = "0.4.0-offline-asr"`；
  - `assembleDebug` + `testDebugUnitTest` 全部通过（**50s，0 警告**），APK 体积 **`307.4 MB`**（含 `lib/arm64-v8a/libsherpa-onnx-jni.so` 25.3 MB、`lib/x86_64/libsherpa-onnx-jni.so` 28.45 MB、`assets/asr/paraformer-zh/model.int8.onnx` 232.1 MB、`tokens.txt` 0.07 MB）。

### 2026-12-30（续五）· 全量审查问题修复（头像叠层置于铭牌上方、横屏限宽、200% 字体与 13/13 pytest 全绿）

- **头像置于名字铭牌上层 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 调整顶部 `Box` 绘制顺序，先绘制圆角白底铭牌「小研」，再在上层绘制圆形动态头像（底缘轻轻压住铭牌上沿，还原参考图叠层质感）；
  - 为铭牌（`≤1.05x`）与底部 TabBar（`≤1.25x`）限制局部 `fontScale`，保障 `200%` 系统大字体下正文完整放大、同时顶部头像与底部栏图文零遮挡/零碰撞。
- **横屏限宽、大字体折行与 44dp 热区 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 首页 `LazyColumn` 增加 `widthIn(max = 720.dp)` 居中约束，防止横屏/宽屏卡片过度拉伸；
  - 主动推送卡片操作按钮行由 `Row` 改为 `FlowRow`，150%–200% 字体自动折行无右裁切；
  - 右上角胶囊内模式与静音按钮热区由 `42×44dp` 扩至 `44×44dp`。
- **消除编译警告与修复 4 条旧后端测试 ([IntelligentUiBlocks.kt](android-app/app/src/main/java/com/classagent/app/ui/IntelligentUiBlocks.kt)、[MarkdownText.kt](android-app/app/src/main/java/com/classagent/app/ui/MarkdownText.kt)、[test_chat.py](server/tests/test_chat.py)、[test_scaffold.py](server/tests/test_scaffold.py))**：
  - 移除非空回调上的多余 `?.`，将已弃用的 `LocalClipboardManager` 替换为系统 `ClipboardManager`，实现 **0 Kotlin 编译警告**；
  - 为旧 `TestClient` 用例补齐 `Host: localhost` 请求头，默认值测试隔离 `.env` 覆盖，自适应在线 LLM 改写表述；
  - **测试结果**：Android `assembleDebug` + `testDebugUnitTest` 全绿（0 警告），Python 后端 **`pytest` 13/13 全绿**。

### 2026-12-30（续四）· 离线中文 ASR 准确率提升至 `99.71%`（多模型实测选型 + 严格纯拼音 STEM 热词词典）

- **严格纯拼音高校 STEM 术语恢复引擎 ([asr_hotwords.py](server/app/providers/asr_hotwords.py)、[asr_local_offline.py](server/app/providers/asr_local_offline.py)、[asr.py](server/app/api/v1/asr.py))**：
  - 内置 146 条高校理工科高频术语词典（高数、线代、概率论、数据结构与算法、计网、操作系统、数据库），并支持按课程传入自定义热词；
  - 仅执行**严格无调拼音精确匹配**（不跨标点/空格），彻底杜绝近似音误伤日常语句（`TRAP-01`「这个方法非常有效，面积也很大」及 8 条官方真实人声 WAV 均 **0 误伤**）；
  - `LocalOfflineASRProvider` 支持自动识别 `Paraformer-zh` / `FireRedASR2-CTC` / `SenseVoice` 引擎，`/api/v1/asr/offline/status` 返回 `engine` 与 `glossary_terms`。
- **三模型同口径横向实测对比（30 句 / 682 字：20 句高校课堂 + 8 句未见 STEM + 2 句防误伤陷阱）**：
  - `FireRedASR2-CTC int8`（740 MB，`RTF = 0.242`）：RAW `92.96%` → +STEM（含近似音）`96.48%`（`trap_FP = 1`，已淘汰清理）；
  - `Paraformer-zh 2025-10-07 int8`（227 MB，`RTF = 0.021`）：RAW `96.33%` → +STEM（纯拼音）`98.68%`（`trap_FP = 0`，已淘汰清理）；
  - **`Paraformer-zh 2023-09-14 int8`（232 MB，`RTF = 0.027`，约 37× 实时，保留为默认）**：
    - Suite B（20 句课堂，463 字）：RAW **`98.06%`**（9 错）→ +STEM **`99.57%`**（仅 2 错，CER `0.43%`）；
    - Suite D（10 句未见 STEM + 防误伤，219 字）：RAW **`98.63%`**（3 错）→ +STEM **`100.00%`**（**0 错**，`trap_FP = 0`）；
    - **合并 30 句（682 字）**：RAW **`98.24%`** → +STEM **`99.71%`**（CER **`0.29%`**，仅 2 字错）；
    - Suite A（8 条真实人声 WAV）：glossary diffs = **`0`**；
    - Suite C（HTTP E2E，`MATH-02` 洛必达法则）：`200 OK`，耗时 `0.155s`，准确率 **`100.00%`**。
- **测试验证 ([benchmark_offline_asr.py](server/scripts/benchmark_offline_asr.py)、[test_offline_asr.py](server/tests/test_offline_asr.py))**：基准脚本 exit `0`（`PASS`），`pytest tests/test_offline_asr.py -v` **6/6 PASSED**（9.15s）。

### 2026-12-30（续三）· 接入本地离线中文 ASR（`sherpa-onnx` + Paraformer-zh）并通过 ≥98% 准确率基准测试

- **本地离线识别引擎与音频处理 ([asr_local_offline.py](server/app/providers/asr_local_offline.py)、[asr_metrics.py](server/app/providers/asr_metrics.py)、[setup_offline_asr.py](server/scripts/setup_offline_asr.py))**：
  - 基于 `sherpa-onnx 2.0.4` + FunASR `sherpa-onnx-paraformer-zh-2023-09-14`（`model.int8.onnx`，232.1 MB，已加入 `.gitignore` 不入库）实现 100% 本地 CPU 离线中文转写；
  - 支持多声道混音与自动重采样至 16kHz 单声道 PCM、长音频能量 VAD 静音切分（保留毫秒级时间戳）以及标准中文 CER/准确率评测（仅去标点与空白，不做词面作弊改写）。
- **配置、注册表与 FastAPI 接口 ([config.py](server/app/core/config.py)、[registry.py](server/app/providers/registry.py)、[asr.py](server/app/api/v1/asr.py)、[router.py](server/app/api/v1/router.py))**：
  - 新增 `GET /api/v1/asr/offline/status` 与 `POST /api/v1/asr/offline/transcribe`（支持 WAV 上传与可选课程热词字段）；`/api/v1/health` 同步暴露 `asr_local_ready`。
- **基准测试与端到端校验 ([benchmark_offline_asr.py](server/scripts/benchmark_offline_asr.py)、[test_offline_asr.py](server/tests/test_offline_asr.py))**：
  - **模型冷加载**：`1.67s`（CPU 4 线程）；
  - **Suite A（官方真实人声 WAV，含普通话/四川/天津/河南/中英混说/8k）**：8 条全部快速转写，`RTF = 0.024–0.029`（约 35–42× 实时）；
  - **Suite B（20 句高校课堂中文基准，463 字，高数/数据结构/计网与系统/课堂提醒，双发音人）**：**原始中文准确率 `98.06%`（CER `1.94%`，仅 9 处字错，14/20 句 100.00% 命中），平均 `RTF = 0.0258`（约 39× 实时）**，达标 ≥98.0%；
  - **Suite C（FastAPI HTTP E2E）**：`status` / `transcribe` 均返回 `200`（6.12s 音频推理耗时 `0.156s`，准确率 `100.00%`）；
  - **`pytest tests/test_offline_asr.py -v`**：**5/5 PASSED**（7.01s）。

### 2026-12-30（续二）· 对齐 `design-agent.md` 规范体系与全自动设计审计

- **统一语义 Design Token 与层级解耦 ([DesignTokens.kt](android-app/app/src/main/java/com/classagent/app/ui/DesignTokens.kt))**：
  - 建立 `LightDesignTokens` / `DarkDesignTokens`、`DesignRadii`、`DesignSpacing`（4dp 基数）、`DesignTouchTargets`（≥44dp）语义层；
  - 新增实色语义容器 `ContentSurfaceCard`，将「我的」页 6 张内容层滚动卡片从常驻液态玻璃切换为实色语义卡片，严格遵循 `design-agent.md` §3.2「Liquid Glass 仅用于浮动功能层（搜索键、右上胶囊、提示胶囊、输入框、弹窗、弹层、底部 TabBar）」。
- **无障碍热区、字号、空状态与减弱动态效果 ([SoulMemorySection.kt](android-app/app/src/main/java/com/classagent/app/ui/SoulMemorySection.kt)、[ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 长期记忆置顶/删除图标、附件移除 `×`、动作日志「撤销」、右上角模式与静音按钮热区提升至 `40–44dp`；
  - 底部 TabBar 标签、后端地址副标题与灵魂/记忆标签字号提升至 `≥12sp`；
  - 新增「长期记忆」与「Agent 主动动作日志」空状态文案；
  - 联动系统 `ANIMATOR_DURATION_SCALE == 0` 减弱动态效果（抽屉与键盘过渡时长置 `0`）。
- **自动化规范单测与 E2E 审计 ([DesignSpecAuditTest.kt](android-app/app/src/test/java/com/classagent/app/ui/DesignSpecAuditTest.kt)、[run_design_audit_e2e.py](scripts/run_design_audit_e2e.py))**：
  - JUnit 校验浅/深色 WCAG 2.1 对比度（深色主文本 `>5.0` 且 `≤17.6`）、`minTouch ≥ 44dp`、间距 `4dp` 倍数与圆角阶梯递增；
  - 全自动脚本覆盖后端 4 项校验（健康 `200`、非白名单 Host `403`、Flash 流式 `Hy4.1 Flash`、Pro 出题 `MiniMax-M4` `ui_card=True`）、干净重启模拟器、XML 热区/无障碍扫描、深浅模式无重建切换与 `150%` 大字体截图矩阵（11 张，0 崩溃 / 0 ANR）。

### 2026-12-30（续一）· 真实用户走查 7 项细节打磨

- **防止暗黑切换重建导致 IME 偏移残留 ([AndroidManifest.xml](android-app/app/src/main/AndroidManifest.xml))**：为 `MainActivity` 添加 `android:configChanges="uiMode|screenSize|orientation|keyboardHidden"`，切换系统深浅色时不再重建 Activity。
- **侧边栏搜索框适配键盘抬升 ([SideDrawerOverlay.kt](android-app/app/src/main/java/com/classagent/app/ui/SideDrawerOverlay.kt))**：为底部搜索 Dock 添加 `.imePadding()`（及对应 import），输入时搜索框不再被软键盘遮挡。
- **学习模式常驻标识与顶部应用内玻璃提示 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 陪学/费曼模式激活时，右上角 `✨` 图标右上角显示 6dp 克制主题色圆点；
  - 新增顶部自动淡出的液态玻璃提示胶囊，替代会遮挡底部 TabBar 的系统默认 `Toast`（模式切换与静音切换）。
- **文案与双色克制优化 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt)、[SoulMemorySection.kt](android-app/app/src/main/java/com/classagent/app/ui/SoulMemorySection.kt))**：
  - 「按建议安排今晚」回复改为自然的「好嘞，已帮你排好今晚：」（仅在自定义非「你」称呼时带前缀，不再念出内部预设名）；
  - 修正「偏好把临时提醒延后到晚间 20:00 提醒」重复用词；
  - 将长期记忆垃圾桶删除图标由高饱和亮红调整为柔和次级灰，保持两色克制。
- **构建与测试**：`assembleDebug` 与 `testDebugUnitTest` 全部通过（40s）。

### 2026-12-30 · 全流程自动化回归测试与 4 项问题修复

- **灵魂设定输入框防换行与历史脏数据清洗 ([SoulMemorySection.kt](android-app/app/src/main/java/com/classagent/app/ui/SoulMemorySection.kt)、[AgentLocalStore.kt](android-app/app/src/main/java/com/classagent/app/data/AgentLocalStore.kt))**：
  - `InlineEditField` 支持 `singleLine` 参数，`Agent 名字` 与 `对你的称呼` 设为单行并过滤 `\r`/`\n`；
  - `AgentLocalStore.load()` 读取时自动清洗历史残留的回车换行，修复「与「小研\n\n\n\n\n」的默契」卡片撑裂与左右输入框高度不齐的问题。
- **自动跟随系统暗黑模式 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 将固定初始 `darkTheme = false` 改为联动 `isSystemInDarkTheme()`（保留应用内手动覆盖开关），实测系统切换深浅模式后全局界面与液态玻璃控件同步切换。
- **代码块横向滚动渐变提示 ([MarkdownText.kt](android-app/app/src/main/java/com/classagent/app/ui/MarkdownText.kt))**：
  - `StyledCodeBlockCard` 在 `canScrollForward` 时于右侧叠加与卡片底色一致的柔和渐变遮罩，提示长代码行支持左右滑动查看。
- **后端首包超时收紧与快速故障转移 ([llm_openai.py](server/app/providers/llm_openai.py))**：
  - 将连接/读取超时由 `10s / 45s` 收紧至 `6s / 18s`，避免个别慢模型首字卡顿时长时间停留在「思考中...」；已部署至云端服务并重启。
- **回归验证**：
  - Android `assembleDebug` 与 `testDebugUnitTest` 全部通过；全程 `logcat` 0 异常；
  - 云端双池轮询实测 `FLASH_1`（2.15s `DeepSeek-V4.1-Flash`）→ `FLASH_2`（2.66s `GLM-5.3-Flash`）→ `FLASH_3`（3.40s `MiniMax-M3.1-Flash`），`QUIZ_PRO`（17.22s `DeepSeek-V4-Pro`，`ui_card=True`）；
  - 模拟器实测：单行「Agent 名字」与「与「小研」的默契」恢复整齐，系统暗黑模式自动切换成功，软键盘抬升验证 `ComposerBar` 正常位于键盘上方。

### 2026-12-29（续一）· 后端启用可逆环境锁、Host 白名单与 `.env.enc` 加密工具

- **运行环境锁与 Host 白名单 ([env_lock.py](server/app/core/env_lock.py)、[config.py](server/app/core/config.py)、[main.py](server/app/main.py))**：
  - 启动时校验当前机器 SHA-256 指纹（`hostname + /etc/machine-id`），仅放行已授权的本地开发机与当前生产服务器；
  - 新增 `HostAllowlistMiddleware`，对非白名单 `Host` 请求直接返回 `403 Forbidden`；
  - 通过 `.env` 中 `ENV_LOCK_ENABLED`、`ENV_LOCK_ALLOWED_FINGERPRINTS`、`ENV_LOCK_ALLOWED_HOSTS` 控制，不在源码中硬编码服务器 IP 或指纹。
- **密钥加密与解密工具 ([env_vault.py](server/scripts/env_vault.py)、[ENV_LOCK_UNLOCK.md](server/ENV_LOCK_UNLOCK.md))**：
  - 基于 `Fernet`（AES-128-CBC + HMAC-SHA256）+ `PBKDF2HMAC` 将 `.env` 加密为 `.env.enc`（已被 `.gitignore` 忽略，`chmod 600`），支持 `--machine-bound` 绑定机器或 `--key` 口令加密，并提供 3 种一键解除/迁移方法。
- **实测验证**：云端已生成 `.env.enc`（1124 bytes）并重启生效，授权请求返回 `200 OK`，伪造 `Host: evil.example.com` 返回 `403 Forbidden`。

### 2026-12-29 · 后端上线双池多模型轮询（日常聊走 Flash 池 / 出题与看板走 Pro 池 + 自动故障转移）

- **配置与池化 ([config.py](server/app/core/config.py)、[registry.py](server/app/providers/registry.py)、[llm_openai.py](server/app/providers/llm_openai.py))**：
  - 新增 `LLM_FAST_MODELS` 与 `LLM_STRONG_MODELS` 环境变量（逗号分隔），向后兼容单模型配置；
  - `OpenAICompatibleLLMProvider` 内置 `itertools.count()` 轮询游标与自动故障转移（任一模型报错/限流/超时且未输出首字时自动切到池内下一个模型），并记录实际命中的 `last_model`；
  - `/api/v1/health` 同步暴露两池模型清单（非敏感）。
- **意图分流路由 ([chat.py](server/app/api/v1/chat.py))**：
  - 日常问答/闲聊（`qa_or_chat`）→ **Flash 池**（8 模型：`DeepSeek-V4.1-Flash`、`GLM-5.3-Flash`、`Qwen3.8-Flash`、`MiniMax-M3.1-Flash`、`Kimi K3.2 Flash`、`MiMo-V2.6-Flash`、`Hy4.1 Flash`、`Doubao-Seed-2.1-Turbo`）；
  - 出题与规划/看板（`quiz` / `planning_progress`）→ **Pro 池**（5 模型：`DeepSeek-V4-Pro`、`Qwen4-Max`、`Qwen3.8-Max`、`Doubao-Seed-2.1-Pro-max`、`MiniMax-M4`）。
- **云端部署与实测**：已部署至 `45.205.29.84:8001` 并重启 `class-agent.service`；实测连续两轮日常对话按顺序命中 `DeepSeek-V4.1-Flash` → `GLM-5.3-Flash`，出题请求命中 Pro 池 `Qwen3.8-Max` 并正常返回互动 `quiz` 卡片。

### 2026-12-28（续十六）· 恢复右上角胶囊浅色模式下的玻璃阴影与折射高光边缘

- **根因**：上一版在外层 `PrismalGlassSurface` 直接挂载 `.clip(RoundedCornerShape(22.dp))`，把组件自身向外部绘制的柔和阴影与高光光晕一起裁掉了，导致浅色纯白底上显得发平。
- **修复 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：移除外层 `.clip`，将 `.clip(RoundedCornerShape(22.dp)).then(capsuleRipple.modifier)` 下沉到内层 `Row` —— 既完全恢复与搜索按钮一致的浅色玻璃投影与折射边缘，又保证拖拽光晕无矩形残影。

### 2026-12-28（续十五）· 修复右上角胶囊拖拽时背后出现矩形光晕残影

- 调整 [ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt) 中修饰符顺序：将 `.graphicsLayer` 提前至 `capsuleRipple.modifier` 之前并补上 `.clip(RoundedCornerShape(22.dp))`，让官方按压/拖拽光晕严格跟随胶囊移动并裁剪在圆角边界内，彻底消除背后矩形残影。

### 2026-12-28（续十四）· 右上角胶囊改用官方 `PrismalAGSL` `PrismalPressRipple` 原生动画曲线与物理引擎

- 在 [ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt) 移除此前手写的 `spring(...)` 与 `detectDragGestures`，直接接入 **`com.styropyr0.prismal.interactive.PrismalPressRipple`**（与官方 `PrismalGlassSurface` / `PrismalGlassButton` 按钮完全同源）：
  - 直接挂载 `capsuleRipple.modifier`（官方按压光晕波纹）与 `capsuleRipple.gestureModifier`（官方弹簧曲线与拖拽阻尼手势）；
  - 通过 `capsuleRipple.pressProgress` 与 `capsuleRipple.offset` 同步驱动胶囊拉伸与回弹（净减 67 行冗余代码），两侧图标点击功能完全保留。

### 2026-12-28（续十三）· 补齐标准 Markdown 表格原生渲染与后端输出规范约束

- **新增 GFM Markdown 表格渲染 ([MarkdownText.kt](android-app/app/src/main/java/com/classagent/app/ui/MarkdownText.kt))**：
  - 根因：此前 `MarkdownText.kt` 仅支持 ` ```ui ` / ` ```openui ` 表格，未解析标准 Markdown `| col | col |` + `|---|---|` 语法，导致模型输出普通对比表时裸露竖线符号；
  - 修复：新增 `MdBlock.MarkdownTable` 与 `StyledMarkdownTableCard()`（圆角卡片、灰底表头、横向滑动防挤压、单元格内同步支持加粗与 `RichMathParagraphText` 行内竖式分式）。
- **后端补充输出规范 ([persona.py](server/app/services/persona.py))**：在系统提示词追加 `【输出规范】`，约定对比表严格使用标准 Markdown 表格或 ` ```openui Table`，数学公式统一 `$...$` / `$$...$$` 与 `\frac{分子}{分母}`，并已同步部署至云服务器 `45.205.29.84:8001` 重启生效。
- **验证**：`./gradlew :app:testDebugUnitTest :app:assembleDebug` 全绿（30s），最新版 APK 已覆盖安装至模拟器。

### 2026-12-28（续十二）· 放行云端 HTTP 白名单、输入框随键盘线性升高、切换 Muse 冷灰蓝配色

- **修复未接入后端根因 ([network_security_config.xml](android-app/app/src/main/res/xml/network_security_config.xml))**：原白名单仅放行 `10.0.2.2` / `127.0.0.1` / `localhost`，导致安卓系统拦截了 `http://45.205.29.84:8001` 并回退本地回复；新增 `45.205.29.84` 域后云端 `DeepSeek-V4.1-Flash` 直连成功。
- **输入框随键盘线性升高 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：监听 `WindowInsets.ime`，使用 `animateDpAsState(tween(180, LinearEasing))` 线性抬升输入框与底渐变模糊层；键盘展开时自动隐藏底部 TabBar 并滚动到最新消息（对齐 Muse 交互）。
- **Muse 冷灰蓝克制配色 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt)、[AmbientBackdrop.kt](android-app/app/src/main/java/com/classagent/app/ui/AmbientBackdrop.kt))**：浅色模式切换为纯白底 `#FFFFFF`、柔和雾灰 AI 气泡 `#ECEEF2`、冷灰蓝用户气泡 `#B8C0CC` 配深字 `#111827`、主强调色收敛为石板蓝 `#4A5B73`，整体沉静耐看。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器完成三图复核（主屏配色、键盘线性抬升、云端 `DeepSeek-V4.1-Flash` 实连 OpenUI 看板）。

### 2026-12-28（续十一）· 后端生产部署至云服务器（`8001` 端口 + `systemd`）并切换至 `DeepSeek-V4.1-Flash`

- **服务器部署**：将 `server/` 通过 `python3.11` + `uv` 部署至 `/opt/class-agent/server`（因服务器 `8000` 端口已被既有 Docker 服务占用，选用空闲 `8001` 端口并放行防火墙），配置 `class-agent.service` `systemd` 守护进程开机自启与异常自动重启；敏感密钥仅保存在服务器本地 `.env`（`chmod 600`），不入库。
- **LLM 切换**：`LLM_FAST_MODEL` / `LLM_STRONG_MODEL` 均切换为 `DeepSeek-V4.1-Flash`（OpenAI 兼容接口）。
- **Android 端默认地址更新 ([ClassAgentApiClient.kt](android-app/app/src/main/java/com/classagent/app/data/ClassAgentApiClient.kt)、[AgentLocalStore.kt](android-app/app/src/main/java/com/classagent/app/data/AgentLocalStore.kt))**：默认后端地址切至云端 `8001` 服务（并自动迁移旧本地默认地址 `10.0.2.2:8000`），支持模拟器与真机直连。
- **实测验证**：外网 `/api/v1/health` 返回 `ok`（`env: production`、`DeepSeek-V4.1-Flash`），`/api/v1/agent/chat/stream` 流式对话响应正常。

### 2026-12-28（续十）· 右上角双图标液态玻璃胶囊补充跟手弹性拖拽动画

- 在 [ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt) 为右上角 `✨ / 🔊` 胶囊叠加 `pointerInput` `detectDragGestures`：
  - 按住拖拽时胶囊带橡皮筋阻尼跟手拉伸平移（横向 `±28px` / 纵向 `±16px`）、动态形变缩放并将边缘色散拉升至 `0.50f`；
  - 松手后以 `Spring.DampingRatioLowBouncy` Q 弹复位，普通轻点 `✨` 与 `🔊` 仍正常触发对应功能。

### 2026-12-28（续九）· 右上角双图标液态玻璃胶囊接入 Q 弹按压回弹与色散动效

- 在 [ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt) 为右上角 `✨ / 🔊` 双图标胶囊绑定 `modeInteraction` / `muteInteraction` 与 `Spring.DampingRatioMediumBouncy` 弹性缩放动画：
  - 按压任意一侧时整颗胶囊 Q 弹形变（`1.09×` × `1.06×`）并向受力侧轻倾 `±3px`；
  - 同步提升通透度与边缘色散（`0.25f → 0.42f`），松手后自然弹性回弹，手感对齐左上角液态玻璃搜索按钮。

### 2026-12-28（续八）· 建立自动化回归测试（JUnit 8 项 + 后端 10 项全绿）并根治两处正则漏网 Bug

- **抽离可单测纯逻辑 ([MarkdownAndQuizLogic.kt](android-app/app/src/main/java/com/classagent/app/ui/MarkdownAndQuizLogic.kt))**：将选择题/文本框分类逻辑抽离出 `@Composable`，新增 **`SAME_LINE_OPTIONS_RE`** 支持同行选项（如 `A. cos x  B. -cos x  C. -sin x  D. sin x`）直接识别为 `CHOICE_ONLY`。
- **新增自动化测试集 ([MathAndQuizParserTest.kt](android-app/app/src/test/java/com/classagent/app/MathAndQuizParserTest.kt))**：覆盖全部真实截图场景（同行选项、带圆点选项、无选项练习题、纯询问「要不要出题」、混合选择+证明、双撇 `f''(x)`、嵌套上标 `e^{-x^2}` 与减号排版）。
- **测试直接抓出并根治的两个真实 Bug ([MathFormulaText.kt](android-app/app/src/main/java/com/classagent/app/ui/MathFormulaText.kt))**：
  1. `F(x) = e^{-x^2}` 中 `AUTO_MATH_RE` 的等号右侧未包含 `\{[^}]+\}`，导致正则在 `{` 处提前截断、把 `{-x^2}` 甩在公式外；
  2. `appendScript()` 未解析花括号内嵌套的 `^2` / `_0`，导致 `e^{-x^2}` 残留 `^` 字符；现已自动转为 `²` / `₀`。
- **验证**：`./gradlew :app:testDebugUnitTest :app:assembleDebug` 全绿（8/8 通过，21s），后端意图分流测试 10/10 通过，最新版 APK 已安装至模拟器。

### 2026-12-28（续七）· 修复含分式段落 `**` 加粗星号裸露与 `dx/dt` / `dy/dx` 拆分问题

- **跨分式 `**...**` 加粗解析 ([MathFormulaText.kt](android-app/app/src/main/java/com/classagent/app/ui/MathFormulaText.kt))**：
  - 根因：`RichMathParagraphText()` 在段落含 `/` 或 `\frac` 时绕过了 `buildInlineAnnotated()`，导致 `**最重要的一件事：...**` 裸露星号；
  - 修复：在 `RichMathParagraphText()` 内增加 `appendBoldAwareText()` 状态机，支持 `**...**` 跨越行内分式无缝加粗（含分式分子/分母字重同步）。
- **完整代数项分式匹配**：将 `INLINE_FRAC_RE` 扩展为匹配完整代数项（`dx/dt`、`dy/dx`、`d²y/dx²`、`3t/2`、`2t/2`、`3/4t`），彻底消除 `d (x/dt)`、`3 (t/2)` 误拆分。

### 2026-12-28（续六）· 明确选择题与文本框互斥边界（修复带圆点 `- A.` 选择题误弹文本框）

- **兼容带列表符号/加粗选项 ([MarkdownText.kt](android-app/app/src/main/java/com/classagent/app/ui/MarkdownText.kt))**：将 `PLAIN_OPTIONS_RE` 扩展为兼容 `- A.`、`• A.`、`* **A.**`、`A)`、`A、` 等格式，解决截图类无序列表选择题未识别出快选胶囊的问题。
- **严格互斥边界**：
  - 含 `A/B/C/D` 选项的**纯选择题** → **仅显示 `快选：A / B / C / D`**，不再误弹 `作答 / 证明输入框`；
  - 无选项的**计算 / 证明 / 练习 / 填空题** → **仅显示 `作答 / 证明输入框`**；
  - 仅当消息**同时包含**选择题选项与显式证明/推导要求（`【计算`、`【证明`、`证明题`、`证明：`、`求证`、`写出.*过程`）时才双显。

### 2026-12-28（续五）· 泛化出题输入框覆盖（消除体验割裂）

- 扩展 [MarkdownText.kt](android-app/app/src/main/java/com/classagent/app/ui/MarkdownText.kt) 中 `PROOF_OR_CALC_RE`，覆盖 `练习 1/2`、`小练习`、`题目 1/2`、`填空题`、`解答题`、`求 f(...)`、`试求`、`求解`、`做完把答案发我`、`我来批改`/`帮你批改`、`请作答`/`请解答` 等全部自然出题话术，统一在气泡底部提供多行「作答 / 证明输入框」+「提交给小研批改」。
- 过滤仅询问是否出题的句子（含「要不要」且无具体题面/批改引导），避免误弹输入框。

### 2026-12-28（续四）· 提升选择题卡片识别率 + 计算/证明题自动提供输入框 + `---` 分隔线渲染

- **后端泛化出题识别 ([chat.py](server/app/api/v1/chat.py))**：将 `_QUIZ_INTENT_RE` 扩展为支持 `出.{0,14}题`、`来.{0,10}题`、`做.{0,10}题`、`给.{0,14}题`、`计算题`、`证明题`、`解答题` 等自然表达；实测「出中值定理的题」已稳定返回结构化 `ui_card: quiz`（3 道含公式单选题）。
- **客户端兜底互动增强 ([MarkdownText.kt](android-app/app/src/main/java/com/classagent/app/ui/MarkdownText.kt))**：
  - 将 Markdown 中的 `---` / `***` / `___` 渲染为原生细分隔线 `HorizontalDivider`；
  - 若模型以纯文本输出 `A/B/C/D` 选项，自动在底部补充 **`快选：A / B / C / D`** 一键点击胶囊；
  - 若回复包含计算题/证明题（`【计算`、`【证明`、`计算题`、`证明题`、`证明：`、`求证`、`求满足` 等），自动提供多行 **「作答 / 证明输入框」+「提交给小研批改」** 按钮。
- **验证**：后端实测通过，`./gradlew :app:assembleDebug` 编译通过（`BUILD SUCCESSFUL in 19s`）并覆盖安装至模拟器。

### 2026-12-28（续三）· 修复正文/列表行内竖式分式、`e^{-x²}` 花括号残留与斜体 `F`/`f`/双撇间距

- **行内竖式分式 (`RichMathParagraphText` + [MarkdownText.kt](android-app/app/src/main/java/com/classagent/app/ui/MarkdownText.kt))**：
  - 根因：上一版仅在块级 `$$...$$` / `FormulaBlock` 中堆叠分式，未覆盖有序列表、无序列表与普通段落；
  - 修复：通过 Compose `InlineTextContent` 在 `Paragraph`、`NumberedItem`、`BulletItem` 内直接将 `(ln e - ln 1)/(e - 1)`、`[f(b)-f(a)]/[g(b)-g(a)]`、`1/(e-1)`、`1/ξ` 与 `\frac{a}{b}` 渲染为**行内上下居中竖式分式**（自动跳过 `http://` / `https://` 链接）。
- **间距与双撇细节 ([MathFormulaText.kt](android-app/app/src/main/java/com/classagent/app/ui/MathFormulaText.kt))**：
  - 在斜体变量（`F`/`f`/`g`/`h`/`φ`）与 `(` / `[` 之间自动插入细空隙（`\u200A`），解决斜体右倾压紧括号的问题；
  - 双重导数 `''` / `′′` 拆分为带细间距的独立 `′ ′`，不再粘连成一坨；
  - 扩展 `AUTO_MATH_RE` 识别 `e^{-x²}`、`e^{-1}`、`[a-zA-Z]^{...}` 与 `φ(a)`，彻底消除原始 `^{...}` 花括号残留。

### 2026-12-28（续二）· 公式细节精修：舒适间距 + 竖式分式自动堆叠

- **舒适阅读间距 ([MathFormulaText.kt](android-app/app/src/main/java/com/classagent/app/ui/MathFormulaText.kt))**：
  - 为公式变量/运算符/上下标增加舒适字距（`0.025–0.03.em`），将导数撇号 `'` 转为排版级 `′` 并适当留白（`0.05.em`），防止 `f'(ξ)` 拥挤粘连；
  - 在中英文与数学公式边界自动插入 `0.35.em` 细空格，并将减号 ` - ` 统一替换为标准数学减号 ` − `。
- **竖式分式渲染 (`DisplayMathBlockView` + [IntelligentUiBlocks.kt](android-app/app/src/main/java/com/classagent/app/ui/IntelligentUiBlocks.kt))**：
  - 新增 `splitEquationSegments()`，支持在等式任意位置同时识别 `\frac{num}{den}` 与带括号斜杠除法（如 `f'(ξ) = (f(b) - f(a)) / (b - a)`），自动渲染为**上下居中竖式分式 + `1.dp` 水平分数线**，并支持超宽公式横向滑动；
  - 将 `FormulaBlock` 同步切换至 `DisplayMathBlockView`。

### 2026-12-28（续一）· 选择题与正文全面适配数学公式排版（衬线斜体 + 真上下标 + 居中块级公式）

- **新增零依赖公式渲染模块 ([MathFormulaText.kt](android-app/app/src/main/java/com/classagent/app/ui/MathFormulaText.kt))**：
  - 支持显式 LaTeX（`$...$`、`\(...\)`、`$$...$$`、`\[...\]`）与希腊字母/箭头/不等号/分式（`\frac{a}{b}` 块级上下分数线）/根号转换；
  - 支持自动识别选择题题干/选项/解析中的常见无 `$` 数学表达（如 `f(x)=|x|`、`f(x)=x²`、`f(x)=sin x`、`f'(x₀) = 0`、`O(n log n)`、`[-1,1]`、`(a,f(a))`、`x 轴`、`ξ`）；
  - 采用类 ChatGPT 学术排版：变量衬线斜体、函数名（`sin`/`cos`/`log`/`lim`）与数字运算符正体衬线、`0.72em` 真 `BaselineShift` 上下标。
- **全量接入**：
  - [QuizModelsAndViews.kt](android-app/app/src/main/java/com/classagent/app/ui/QuizModelsAndViews.kt)：选项列表、错题解析标题/正确答案/详情全部启用 `formatMathText()`；
  - [MarkdownText.kt](android-app/app/src/main/java/com/classagent/app/ui/MarkdownText.kt)：新增 `MdBlock.DisplayMath` 居中公式块，并在行内文本与加粗文本内自动渲染行内公式。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器实测高数小测卡片，复核 `f(x)=x²`、`f(x)=x³`、`f(x)=|x|`、`f(x)=sin x` 与 `[-1,1]` 渲染清晰锐利。

### 2026-12-28 · 接入 OpenUI Lang 声明式互动引擎 + 意图分流与按需工具调用（彻底消除提示词溢出）

- **原生 OpenUI Lang 引擎 ([OpenUiEngine.kt](android-app/app/src/main/java/com/classagent/app/ui/OpenUiEngine.kt))**：参考 [thesysdev/openui](https://github.com/thesysdev/openui) 实现逐行声明式 ` ```openui ` 解析器与渐进渲染器，内置 **16+ 类双色克制原生 Jetpack Compose 组件**：
  - 布局与导航：`Stack`、`Card`、`Tabs`/`TabItem`（可切换标签页）、`Accordion`/`AccordionItem`（可折叠手风琴）、`Carousel`；
  - 原生 `Canvas` 数据可视化：`BarChart`（峰值高亮柱状图）、`LineChart`（渐变趋势折线图）、`DonutChart`/`PieChart`（双色环形占比图）、`StatGrid`/`Stat`（KPI 指标网格）、`ProgressRing`（环形进度仪表盘）；
  - 交互学习控件：`Timeline`/`TimelineItem`（时间线规划）、`SliderCalc`（可拖动滑块）、`Steps`、`SegmentedCompare`、`Table`、`Callout`、`Badges`、`Buttons`（`@ToAssistant(...)` 一键回传小研）。
- **Markdown 接入与快捷入口 ([MarkdownText.kt](android-app/app/src/main/java/com/classagent/app/ui/MarkdownText.kt)、[SideDrawerOverlay.kt](android-app/app/src/main/java/com/classagent/app/ui/SideDrawerOverlay.kt))**：并行支持 ` ```openui ` 与既有 ` ```ui ` 代码块；侧边栏新增「OpenUI 互动看板」一键体验。
- **意图分流 + 硬规则 + OpenAI Tool Calling（[chat.py](server/app/api/v1/chat.py)、[persona.py](server/app/services/persona.py)、[llm_openai.py](server/app/providers/llm_openai.py)）**：
  - 在 `system_prompt` 最顶部加入硬规则：「先直接回答用户当前的问题。状态看板、规划、统计、作业提醒只在用户明确问到相关话题时出现，禁止主动附带。」
  - 新增 `_classify_intent()`：`qa_or_chat`（如 `Python怎么弄`）仅注入人设与最多 3 条非课程偏好记忆；`planning_progress` 才开启 `get_study_memories` / `get_learning_snapshot` 工具调用，由模型按需主动查数据，不再全量硬塞提示词。
  - 同步收紧 [CreativeFeatureCards.kt](android-app/app/src/main/java/com/classagent/app/ui/CreativeFeatureCards.kt) 的 `detectFocusTimer`，避免看板/图表请求里的「专注」误触发番茄钟。
- **实机验证**：
  - 后端实测带 3 条无关课程/作业/专注记忆发送 `Python怎么弄` → 零溢出、纯 Python 起步指引；
  - `./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器实测点击「OpenUI 互动看板」，验证模型真实调用工具后流式渲染 `StatGrid`、`Tabs`、`DonutChart`、`BarChart`、`LineChart`、`Timeline`、`SliderCalc`、`Accordion` 与 `Buttons` 全部正常交互。

### 2026-12-27（续二十二）· 底部液态玻璃 TabBar 折射强度调至 `80.dp`

- 将 [ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt) 中 `PrismalGlassBottomTabs` 的 `refractionAmount` 由 `26.dp` 调整为 **`80.dp`**（匹配参考截图 `Refraction amount: 80 pt`）。
- `./gradlew :app:assembleDebug` 编译通过，并在 `Pixel_8_API_37` 模拟器截图复核边缘折射质感。

### 2026-12-27（续二十一）· 全量接入官方 Tabler Icons（保留学习模式 `✨` 图标不变）

- **官方矢量资源拉取与封装**：从 [tabler/tabler-icons](https://github.com/tabler/tabler-icons) 仓库拉取 40 个官方 SVG（含 3 个 `filled` 激活态图标：`message-circle`、`folder`、`user`），转换为原生 24×24 Android Vector Drawable（`android-app/app/src/main/res/drawable/ic_tabler_*.xml`），并新增 [TablerIcons.kt](android-app/app/src/main/java/com/classagent/app/ui/TablerIcons.kt) 统一提供 Compose `ImageVector`。
- **全页面替换**：更新 `ClassAgentComposeApp.kt`、`SideDrawerOverlay.kt`、`CreativeFeatureCards.kt`、`IntelligentUiBlocks.kt`、`MarkdownText.kt`、`SoulMemorySection.kt`，全应用图标统一为 Tabler 2px 圆头几何线宽风格；严格保留右上角**学习模式**切换按钮原图标 `Icons.Rounded.AutoAwesome`（`✨`）不变。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过（零报错），在 `Pixel_8_API_37` 模拟器截图复核主界面与侧边栏全部图标渲染清晰、线宽统一。

### 2026-12-27（续二十）· Muse 风格线性推进动画与主界面圆角卡片化

- **线性推进交互 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：
  - 使用 `animateFloatAsState` + `tween(durationMillis = 240, easing = LinearEasing)` 统一驱动侧边栏与主界面联动；
  - 展开时主界面**线性右推** 80% 屏宽，并同步将边缘圆角由 `0.dp` 过渡至 `28.dp`（附柔和阴影与细描边），点击右侧露出的圆角主界面即可线性收起；
  - 底层侧边栏同步做轻视差线性滑入（`-22%` 偏移），保持 60fps 顺滑观感。
- **侧边栏底层重构 ([SideDrawerOverlay.kt](android-app/app/src/main/java/com/classagent/app/ui/SideDrawerOverlay.kt))**：重构为 `GlassSideDrawerContent`，置于主界面下方，浅色 `#F3F4F6` / 深色 `#0A0B0E` 纯净底衬托浮起的圆角主界面，完整保留 Muse 间距、字号、图标与 `46.dp` 底部停靠栏比例。
- **实机验证**：`./gradlew :app:assembleDebug` 零报错零新增警告编译通过，在 `Pixel_8_API_37` 模拟器截图复核确认圆角右推形态与比例精准。

### 2026-12-27（续十九）· 严格对齐 Muse 侧边栏间距、字号、图标比例与重心平衡

- **排版与比例精修 ([SideDrawerOverlay.kt](android-app/app/src/main/java/com/classagent/app/ui/SideDrawerOverlay.kt))**：
  - 顶部标题调整为 `24.sp` SemiBold，右侧关闭圆钮放大至 `42.dp`（图标 `20.dp`），与标题形成平衡；
  - 分组标题采用 `13.sp` 中性灰，移除分组间的水平分隔线，改为 `24.dp` 呼吸留白；
  - 导航行与快捷项统一为 `48.dp` 行高、`16.sp` 字号、`22–23.dp` 图标、`16.dp` 图文间距，激活项切换为实心图标 + 单色中性胶囊底（与 Muse 一致）；
  - 侧边栏右边缘改为直角直边 + `0.6.dp` 细分割线，底部停靠栏放大至 `46.dp`（`设置 | 搜索 | 回到对话`）并压稳底部视觉重心；
  - 「更多」扩充为 7 项均衡入口（新增「陪学引导模式」「费曼教学模式」），彻底消除下半屏空洞与头重脚轻感。
- **接线与验证 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：补齐 `study_mode` / `feynman_mode` 快捷切换；`./gradlew :app:assembleDebug` 零报错零新增警告编译通过，并在 `Pixel_8_API_37` 模拟器截图比对复核。

### 2026-12-27（续十八）· 搜索按钮改为 Muse 风格左侧液态玻璃侧边栏

- **新增组件 ([SideDrawerOverlay.kt](android-app/app/src/main/java/com/classagent/app/ui/SideDrawerOverlay.kt))**：封装 `GlassSideDrawerOverlay`，占屏宽 80%、圆角液态玻璃滑出面板（`blurRadius = 26.dp`、`chromaticAberration = 0.12f`），内置：
  - 顶部 `小研` 标题与关闭按钮（`Row(height = 40.dp)` + `SpaceBetween` 严格水平居中对齐）；
  - 页面导航（主对话 / 课堂档案 / 灵魂与记忆）；
  - 快捷学习入口（错题本重练、本周学习周报、25 分钟番茄钟、思维导图梳理、来 3 道 Python 选择题）；
  - 底部 `设置 | 搜索 | 回到对话` 停靠栏，支持实时搜索对话与长期记忆；
  - 右侧留白轻遮罩保持背景通透，点击即收起；同时将 `MenuBook` 迁移至 `Icons.AutoMirrored.Rounded.MenuBook` 消除弃用警告。
- **接线与实机验证 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：将左上角搜索按钮的居中弹窗替换为 `GlassSideDrawerOverlay`；`./gradlew :app:assembleDebug` 零报错零新增警告编译通过，并在 `Pixel_8_API_37` 模拟器截图复核确认标题对齐、圆角玻璃、导航间距与底部停靠栏渲染无误。

### 2026-12-27（续十七）· `+` 菜单改为从按钮正上方锚定弹出的 `PrismalGlassMenu`

- **锚定弹层 (`ClassAgentComposeApp.kt`)**：将 `+` 按钮的居中弹窗改为官方 `PrismalGlassMenu` + `Modifier.prismalMenuAnchor`，直接从 `+` 按钮正上方展开 `相机 / 照片 / 文件` 液态玻璃菜单（含图标、透明背景无压暗、清除 `FLAG_DIM_BEHIND`），对齐 Muse 交互手感。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器截图复核，弹层精准锚定在 `+` 按钮上方、液态玻璃折射通透。

### 2026-12-27（续十六）· 全量替换原生 `AlertDialog` 为应用内 `PrismalGlassModalDialog` 液态玻璃弹窗

- **新增组件 ([GlassModalOverlay.kt](android-app/app/src/main/java/com/classagent/app/ui/GlassModalOverlay.kt))**：封装 `PrismalGlassModalDialog` 与 `GlassDialogButton`，直接在应用根层采样 `contentBackdrop` 渲染液态玻璃弹层（`blurRadius = 24.dp`、`chromaticAberration = 0.18f`），彻底告别系统 `Dialog` 紫灰底与背景压暗。
- **全量替换 (`ClassAgentComposeApp.kt`)**：将全部 5 处原生 `AlertDialog`（添加内容、档案详情、搜索对话与记忆、录音与隐私说明、课堂记录详情）统一替换为应用内液态玻璃弹窗，完整适配深色/浅色双主题。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器点击 `+` 截图复核，背景 100% 通透明亮、液态玻璃折射自然。

### 2026-12-27（续十五）· 修复暗黑模式下底部 TabBar 泛白与状态栏图标反色

- **根因**：`PrismalGlassBottomTabs` 内部读取 `isSystemInDarkTheme()`（浅色 `0xFFFAFAFA` / 深色 `0xFF121212`），应用内切换深色时系统仍为浅色导致底栏沿用浅色玻璃。
- **修复 ([ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt))**：通过 `CompositionLocalProvider(LocalConfiguration provides themedConfig)` 将应用内 `darkTheme` 同步到 `UI_MODE_NIGHT_YES / NO`，让全部 `PrismalAGSL` 组件自动切换为官方原生深色玻璃；同步通过 `WindowCompat.getInsetsController` 自动切换状态栏与导航条图标明暗色。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在模拟器切换深色模式截图复核，底部 TabBar 呈现通透深色烟熏玻璃质感。

### 2026-12-27（续十四）· 移除 `PrismalGlassMenu` 弹层背景压暗遮罩

- 在 [ClassAgentComposeApp.kt](android-app/app/src/main/java/com/classagent/app/ui/ClassAgentComposeApp.kt) 为 `PrismalGlassMenu` 设置 `scrimColor = Color.Transparent`，并在弹层内部清除 Android `Dialog` 默认的 `FLAG_DIM_BEHIND`（`setDimAmount(0f)`），弹层展开时背景保持 100% 通透明亮不再变灰。

### 2026-12-27（续十三）· 学习模式收归右上角 `✨` 官方 `PrismalGlassMenu` 液态玻璃弹层

- **官方组件接入 (`ClassAgentComposeApp.kt`)**：保留右上角双图标胶囊原本的 `AutoAwesome`（`✨`）图标不变，绑定 `Modifier.prismalMenuAnchor` 与官方 `PrismalAGSL v1.0.9` 的 **`PrismalGlassMenu`** / `PrismalGlassMenuItem` / `PrismalGlassMenuDivider` 弹层，提供 **普通对话 / 陪学引导 / 费曼教学 / 灵魂与记忆设置**（激活非普通模式时 `✨` 图标高亮主题蓝）。
- **输入栏进一步精简**：移除底部输入栏内的模式胶囊，精简为 `+ | 发消息或长按说话…… | 录音`。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器（`PID: 11922`）点击 `✨` 截图复核液态玻璃弹层与勾选项渲染正常。

### 2026-12-27（续十二）· 快捷语音提问改为长按输入框直接触发

- 将快捷语音提问（`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`）从 `+` 菜单移出，改为**长按底部输入框**直接触发（含震动反馈 `HapticFeedbackType.LongPress`），占位提示更新为「发消息或长按说话……」；`+` 菜单精简为「相册选图 / 相机拍照 / 选择文件」。

### 2026-12-27（续十一）· 输入栏 `+` 多模态入口、一键导出 Markdown、快捷语音提问与深色精修

- **新增工具模块 ([AttachmentAndExportHelpers.kt](android-app/app/src/main/java/com/classagent/app/ui/AttachmentAndExportHelpers.kt))**：封装 `shareMarkdown()` 系统分享导出（`ACTION_SEND`）与 `queryDisplayName()` 附件文件名读取。
- **输入框左侧 `+` 菜单 (`ClassAgentComposeApp.kt`)**：新增圆形 `+` 入口，支持 **相册选图**（`GetContent`）、**相机拍照**（`TakePicturePreview` 缩略图预览）、**选择文件**（`OpenDocument`）及 **快捷语音提问**（`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`，与后台长课堂录音区分）；输入栏上方自动显示待发附件预览胶囊并支持 `×` 移除，发送后在用户气泡内展示附件标签。
- **一键导出笔记与周报**：AI 回复气泡底部（非流式且超过 18 字）与「本周学习周报」卡片均新增「导出」/「导出 Markdown 周报」按钮。
- **深色模式精修**：适配深色下的头像外圈边框、单选圆点中心底色与附件预览/弹窗对比度，保持全页视觉统一。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器（`PID: 11433`）截图复核确认 `+` 按钮对齐与功能菜单正常。

### 2026-12-27（续十）· 统一 `pills` / `layers` 默认配色为中性灰，高亮改为显式 `highlight: true`

- 调整 [IntelligentUiBlocks.kt](android-app/app/src/main/java/com/classagent/app/ui/IntelligentUiBlocks.kt)：移除 `LayersBlock` 对首项（`i == 0`）的默认标蓝逻辑，并将 `PillsBlock` 改为仅在显式传 `"highlight": true` 或用户手动点选时才切换蓝色，消除并列条目色彩不一的违和感。

### 2026-12-27（续九）· `pills` 标签升级为可点击单选 / 多选互动发送

- **互动升级 (`IntelligentUiBlocks.kt`)**：`PillsBlock` 支持点击切换选中状态（主色蓝高亮）；选中 1 项或多项后下方自动出现「确认选择：…」/「发送已选（N 项）」与「清空」按钮，一键将选择回传对话流供小研继续引导。

### 2026-12-27（续八）· 加固费曼/陪学提示词工程，消除模式串味与记忆硬塞

- **提示词优先级重构 (`server/app/api/v1/chat.py`)**：将 `feynman_mode` 与 `study_mode` 角色规则前置到系统提示词最顶部（覆写默认助手行为）；补充短输入主题词（如 `python`）引导规范与禁止主动吐代码/周报的负向约束。
- **记忆引用边界 (`server/app/services/persona.py`)**：明确仅在与当前话题直接相关时自然引用长期记忆，严禁强行把无关科目（高数/历史周报）硬塞进无关对话。
- **实测验证**：重启后端后重放 `feynman_mode=true` + `"python"`（携带高数与数据结构记忆），`agnes-3.0-pro` 稳定以同学口吻回应并给出 `pills` 子主题标签（`列表与切片`、`字典与集合`、`函数与装饰器`、`面向对象`），不再跑偏。

### 2026-12-27（续七）· 上线 6 项 Personal Agent 创意功能

- **对话自动记忆胶囊 (`AutoMemoryChip`)**：识别偏好、考试、截止日期等表述后，在回复气泡下方自动给出 `+ 记住：...` 一键存入长期记忆并持久化。
- **错题本 + 艾宾浩斯重练 (`WrongQuestionItem`)**：随堂小测错题自动收录并持久化至 `AgentLocalStore.kt`，在「课堂档案」页提供 `错题本（N）` 一键发起薄弱题重练。
- **聊内陪学番茄钟 (`FocusTimerCardView`)**：发送「陪我…分钟 / 番茄钟 / 专注计时」直接弹出实时倒计时卡片（暂停/继续/完成打卡，计入默契度与动作日志）。
- **可展开知识点关系树 (`mindmap`)**：`IntelligentUiBlocks.kt` 扩充第 9 类原生组件（`mindmap`），支持展开/折叠节点，点击任意子分支直接向小研追问；同步写入 `chat.py` 自由组合协议。
- **费曼教学模式 (`feynman_mode`)**：输入栏模式胶囊升级为三态循环（`普通 → 陪学 → 费曼`），费曼模式下由你讲给小研听、小研扮演同学追问并输出 `pills` + `table` 诊断。
- **本周学习周报 (`WeeklyReportCardView`)**：在「课堂档案」一键点击或对话询问「本周周报」即可生成含已录课堂、长期记忆、待重练错题与默契分的成长周报卡片。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器截图复核确认显示与对齐正常。

### 2026-12-27（续六）· 「课堂档案」「我的」双色统一、单节课删除闭环与 `.ics` 课表导入

- **课表解析与动态简报 (`IcsScheduleParser.kt` + `AgentLocalStore.kt`)**：新增零依赖 RFC 5545 `.ics` 解析器与本地持久化；导入课表后自动同步并动态生成「对话」页首条「今日简报」卡片。
- **「课堂档案」页升级**：统一为「中性白灰 + 单一主题蓝」双色极简风，顶部新增 `.ics` 课表导入卡片（`ActivityResultContracts.OpenDocument`）；点击档案卡片可查看详情并**一键删除单节课全部数据**（隐私合规闭环）。
- **「我的」页升级**：后端连接状态卡统一双色风格，支持点击右侧「地址」内联编辑并持久化后端 URL（便于真机连局域网 IP 联调演示）。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器截图复核确认两页视觉统一、标题锐利清晰。

### 2026-12-27（续五）· 头像外框保持静止并接入原生多帧 GIF 播放

- 新增 [NativeAnimatedAvatar.kt](android-app/app/src/main/java/com/classagent/app/ui/NativeAnimatedAvatar.kt)，基于 Android 原生 `ImageDecoder` + `AnimatedImageDrawable`（API 28+）直接循环播放多帧 GIF。
- 导入 4 个原始动态 GIF 至 `android-app/app/src/main/res/raw/`（`avatar_idle.gif`、`avatar_thinking.gif`、`avatar_typing.gif`、`avatar_listening.gif`），移除旧静态 PNG 与外圆圈缩放/晃动动画，外框保持完全静止，动画由 GIF 原帧驱动。

### 2026-12-27（续四）· 顶部头像升级为四态联动动画头像

- **四态头像资源 (`android-app/app/src/main/res/drawable/`)**：导入 `avatar_idle.png`（待机）、`avatar_thinking.png`（捧水晶球 · 思考中）、`avatar_typing.png`（戴耳机敲电脑 · 输入中）与 `avatar_listening.png`（听课中）。
- **状态驱动动效 (`ClassAgentComposeApp.kt`)**：新增 `AgentAvatarState` 联动流式对话与录音状态，叠加 `Crossfade` 过渡、呼吸/敲键盘律动/水晶球脉动缩放与动态边框色及状态胶囊文案（`小研` / `思考中…` / `输入中…` / `听课中`）。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器（`PID: 8368`）截图复核确认显示与对齐正常。

### 2026-12-27（续三）· 本地持久化存储、陪学引导模式（Study Mode）与录音自动归档

- **Android 本地持久化 (`AgentLocalStore.kt`)**：新增零依赖原子 JSON 持久化，自动保存并恢复灵魂设定（`soul`）、长期记忆（`memories`）、课堂档案（`archives`）、动作日志（`actionLogs`）、默契统计（采纳/撤销/忽略）、陪学模式开关与后端地址配置。
- **陪学引导模式（Study Mode）**：底部输入栏左侧新增极简「陪学」胶囊开关；开启后透传 `study_mode: true` 至 `POST /api/v1/agent/chat/stream`，后端注入苏格拉底式启发教学提示词（不直接给作业答案，改为分步提示与追问引导）。
- **录音结束自动归档**：停止课堂录音时自动将本节日期、时长与快捷标记数写入 `课堂档案` 并本地持久化。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器（`PID: 8120`）截图复核确认无崩溃、输入栏「陪学」胶囊对齐正常。

### 2026-12-27（续二）· 随堂小测支持按需出现「解释你的思路」开放输入框

- **后端 (`server/app/api/v1/chat.py`)**：出题 JSON 协议新增可选字段 `open_prompt`，仅当题目涉及原理/设计/较难易混淆时由模型生成追问，简单记忆题留空保持极简。
- **Android (`android-app/`)**：`QuizCard` 新增 `openPrompt` / `openAnswer`，`QuizModelsAndViews.kt` 仅在 `openPrompt` 非空时于提交按钮上方渲染多行思路输入框；提交后将用户思路同时写入汇总气泡与多轮 `historyTurns` 上下文，供模型点评判断依据。
- **实机验证**：`./gradlew :app:assembleDebug` 编译通过并在 `Pixel_8_API_37` 模拟器截图复核确认显示与交互正常。

### 2026-12-27（晚）· 豆包式沉浸渐进模糊 UI、SSE 流式打字机与 Intelligent UI 原生互动卡片体系

- **视觉与交互重构 (`android-app/`)**：
  - 新增 `EdgeProgressiveBlur.kt` 实现上下边缘到边缘（edge-to-edge）通透渐进高斯模糊（`PrismalGradientGlassPanel` + `BlendMode.DstIn` 分档渐隐），并收紧「课堂档案」「我的」两页顶部模糊带避免静态标题发灰。
  - 参考豆包/Muse 布局重绘「对话」页顶部悬浮三段式玻璃栏（左搜索圆钮、中 3D 头像 `agent_avatar.jpg` + 名称胶囊、右双图标胶囊并修复垂直居中），全屏统一为「中性白灰 + 单一主题蓝 `#2563EB`」双色克制配色；底部输入栏加大模糊半径至 `28.dp` 减少透字，AI 长回复框调整为 `fillMaxWidth()` 与卡片左右齐平。
- **真实云端流式对话 (`server/` + `android-app/`)**：
  - 后端 `llm_openai.py` 与 `chat.py` 新增 `stream_chat_text()` 与 `POST /api/v1/agent/chat/stream`（`text/event-stream`），支持多轮 `history` 上下文（最多 12 轮、单轮 4000 字符）与分段超时，接入真实 `agnes-3.0-flash` / `agnes-3.0-pro`（密钥存于 `.gitignore` 忽略的 `server/.env`）。
  - Android `ClassAgentApiClient.kt` 新增 `streamChat()` SSE 解析与 `try/finally` 收尾，消除流式卡顿与光标常亮，自动过滤首包前导空行。
- **Markdown 与 ChatGPT 风格代码块**：新增 `MarkdownText.kt`，支持流式安全粗体、悬挂缩进列表、标题、行内代码，以及带语言头部（`</> Python` 等）、一键「复制」按钮与基础语法高亮的 `StyledCodeBlockCard`。
- **Intelligent UI 原生互动卡片与自动随堂小测**：
  - 新增 `QuizModelsAndViews.kt` 实现 ChatGPT 式单选答题卡（进度徽章、未答完禁提交、自动批改表、错题讲解），支持「带我回顾」触发及对话内出题意图自动识别（SSE `ui_card: quiz`），并将完整题干、选项、作答与解析透传回 `history` 供追问讲解。
  - 新增 `IntelligentUiBlocks.kt` 与 `` ```ui `` 流式协议，支持模型自由组合 8 类原生组件：`pills`、`flow`、`layers`、`table`、`formula`、`checklist`（可勾选+进度条）、`comparison`（双列对比）、`flashcard`（点击翻面+切换）。
- **实机验证**：在 `Pixel_8_API_37` 模拟器完成多轮编译安装与截图复核（最新 `PID: 6721` 后重装稳定运行），验证流式 `agnes-3.0-pro` 自主组合 `comparison`、代码高亮卡片、交互 `flashcard` 与动态 `Python · 随堂小测` 全链路跑通。

### 2026-12-27（联调）· 前后端最小联调打通（Android 模拟器 ↔ FastAPI）

- **后端 (`server/`)**：新增 `POST /api/v1/agent/chat`（支持 `soul` 与 `memories` 注入；配置 `LLM_STRONG_*` 后直连云端模型，未配置时走本地人格化回退），新增 `tests/test_chat.py`，`pytest` **7/7 passed**。
- **Android (`android-app/`)**：新增 `network_security_config.xml`（仅放行 `10.0.2.2`/`127.0.0.1`/`localhost` 调试 HTTP）与 `ClassAgentApiClient.kt`；接入 `/api/v1/health` 连通检测、`/api/v1/agent/chat` 实时对话调用（离线自动降级本地演示）以及「我的」页在线状态与点击重连卡片。
- **实机验证**：已重启 `Pixel_8_API_37` 模拟器与本地 FastAPI（`0.0.0.0:8000`），`./gradlew :app:assembleDebug` `26s` 编译通过，`PID: 3585` 稳定运行；截屏确认「我的」页显示绿色 **`FastAPI 在线 · LLM: agnes`**。

### 2026-12-27（续）· 长期记忆、灵魂培养与默契系统全栈落地

- **架构设计**：新增 [docs/soul-and-memory-design.md](docs/soul-and-memory-design.md)，定义 3 层记忆（画像 `profile` / 情景 `episodic` / 习惯 `habit`）、灵魂培养参数、默契度公式、Prompt 注入模板与卡片反馈闭环。
- **后端服务 (`server/`)**：新增 `AgentSoul` 与 `AgentMemory`（含 `pgvector` HNSW 向量索引）ORM 模型及 Alembic 迁移 `0002_soul_and_memory.py`；新增 `app/services/persona.py` 与 REST 接口（`GET/PUT /api/v1/agent/soul`、`GET/POST /api/v1/agent/memories`、`PATCH/DELETE /api/v1/agent/memories/{id}`、`GET /api/v1/agent/rapport`）；新增单元测试 `tests/test_soul_memory.py`，`pytest` **6/6 passed**。
- **Android 客户端 (`android-app/`)**：新增 [SoulModels.kt](android-app/app/src/main/java/com/classagent/app/ui/SoulModels.kt) 与 [SoulMemorySection.kt](android-app/app/src/main/java/com/classagent/app/ui/SoulMemorySection.kt)，在「我的」页上线**默契成长卡**、**培养它的灵魂卡**（4 种性格预设、名字/称呼/自定义规则）与**长期记忆管理卡**（分类筛选、置顶、忘记、新增）；改动实时联动「对话」顶栏与下一句回复语气及记忆引用。
- **实机验证**：`./gradlew :app:assembleDebug` `28s` 编译通过，`emulator-5554`（`PID: 9716`）稳定运行并完成截屏目检确认。

### 2026-12-27 · 重构为 Muse 式 Personal Agent 对话主屏

- **交互重构 (`android-app/`)**：由工具型 5-Tab 精简为极简 3-Tab（`对话` · `课堂档案` · `我的`），打开即进入 Personal Agent 对话主屏；保持极简纯色背景与 `PrismalAGSL v1.0.9`。
- **主动服务对话卡片**：在聊天流中直接推送今日简报、临近作业催办（「写入日历」「标记已完成」「回听原句」）、复习提醒（「带我回顾」「今晚再提醒」）与课后总结卡，操作自动写入「我的」中的 Agent 动作日志并支持撤销。
- **课堂录音入口与灵动条**：录音按钮收归底部输入框右侧「录音」胶囊；录音中顶部自动展开「灵动条」（实时计时 + 一键「没听懂」「重要」「结束」+ 点击展开详情），并持续打通通知栏与耳机按键 `RecordingMarkerBus`。
- **实机验证**：`./gradlew :app:assembleDebug` `26s` 编译通过，`emulator-5554`（`PID: 9023`）运行稳定并完成截屏目检。

### 2026-12-26（深夜）· `android-app/` 液态玻璃组件切换为 PrismalAGSL v1.0.9

- **依赖切换**：原生 Compose 客户端 `android-app/` 切换为开源库 [styropyr0/PrismalAGSL](https://github.com/styropyr0/PrismalAGSL)（`v1.0.9`，MIT License，通过 JitPack 引入，升级 `compose-bom:2026.06.01`、`compileSdk = 37`）。
- **组件替换**：使用官方 `rememberPrismalGlassLayer` / `prismalGlassLayer`、`PrismalGlassSurface`、`PrismalGlassButton`、`PrismalGlassToggle` 与 `PrismalGlassBottomTabs`（带可拖拽液态水滴选区与 RGB 色散开关），移除 `android-app/` 内的旧 Qyin 源码副本（原 Flutter 目录 `app/` 与 `packages/liquid_glass_ui/` 仍完整保留）。
- **背景还原**：将 `AmbientBackdropPainter` 恢复为极简纯色背景（浅色 `#F8FAFC` / 深色 `#0F172A`），移除所有装饰光球与弧线。

### 2026-12-26（夜）· 转为原生 Android Jetpack Compose（保留原 Flutter 目录）

- **说明**：客户端正式转为原生 **Kotlin + Jetpack Compose** 工程（目录：`android-app/`），**直接接入原仓库 `Qyin24/qyin-liquid-glass` 3.0.1 的 `core/*.java` 与 `compose/*.kt` 官方源码**（AGSL `RuntimeShader` 真折射，默认 **水晶 `material = 0f` + 柔和 `Reflection.SOFT`**）。
- **原生集成**：复用 `RecordingForegroundService.kt`（前台录音 + WakeLock + 通知栏与 `MediaSessionCompat` 耳机快捷打点），改用 Kotlin `RecordingMarkerBus`（`SharedFlow`）直连 Compose UI，移除跨端 Channel 桥接。
- **保留目录**：原 Flutter 目录 `app/` 与 `packages/liquid_glass_ui/` 暂不删除，供对比与参考。

### 2026-12-26（晚）· Android 实机跑通、前台录音权限修复与 Qyin 水晶柔和液态玻璃升级

- **Flutter & Android 工程打通**：完成 `Flutter 3.50.4`（`Dart 3.14.4`）与 `NDK 28.2.13676358` 安装配置；补齐 `app/android/` Gradle 工程文件（`com.classagent.app`、`minSdk = 26`、核心库脱糖、`androidx.media:media:1.7.0`、`kotlin.incremental=false`），升级插件兼容 Flutter 3.50（`record ^7.2.0`、`workmanager ^0.10.11`、`file_picker ^13.6.3`），Drift `build_runner` 生成成功，`ClassAgentApp` 冒烟测试就绪。
- **前台录音崩溃修复**：定位并修复 `targetSDK=36` 下启动 `microphone` 前台服务缺少运行时 `RECORD_AUDIO` 权限导致的 `SecurityException` 闪退。在 `MainActivity.kt` 增加动态权限申请（`RECORD_AUDIO` + Android 13+ `POST_NOTIFICATIONS`），在 `RecordingForegroundService.kt` 增加二次校验与 `ServiceCompat.startForeground` + `SecurityException` 兜底，在 `recording_page.dart` 增加拒权友好提示。
- **液态玻璃着色器与交互升级 (`packages/liquid_glass_ui/`)**：
  - 将 `Qyin24/qyin-liquid-glass` 3.0.1（`GlassShader.java`）移植为控件局部坐标 GLSL 片元着色器 `shaders/qyin_liquid_glass.frag`，采用「原生 `BackdropFilter` 实时高斯模糊底层 + 局部坐标 `CustomPaint` 着色器表层」，彻底消除 Android Impeller 局部重绘偏移与黑块问题，编译零警告。
  - 全局切换为 **水晶（`surfaceMaterial: 0.0`）+ 柔和（`GlassReflectionStyle.soft`，`layeredAlpha: 0.56`）** 档位，下调水晶模糊半径并将 `layeredAlpha` 接入 `uShine`，统一移除各组件硬编码 `material` 覆盖。
  - 升级 `GlassNavBar` 为可按住横向连续拖动且按邻近度放大图标/文字（`1.18x` / `1.08x`）的折射镜片；升级 `GlassButton` 支持非线性阻尼拖拽、拉伸、追光与弹簧回弹；升级多色柔光弧线壁纸增强通透感。
- **实机验证**：在 `Pixel_8_API_37`（`emulator-5554`）完成 `flutter build apk --debug`（`29.3s`，零警告）、安装启动与多轮截屏目检确认，无运行时崩溃或 `impeller:E` 错误。

### 2026-12-26 · Week 1 工程脚手架初始化与 GitHub 仓库上线

- **架构与实施设计**：完成 `docs/architecture-and-mvp-design.md`，明确初赛 MVP 范围边界、复赛预留扩展、双遍转写时间戳锚点对齐、修正闭环、REST/WS 契约与三周冲刺排期。
- **后端服务 (`server/`)**：初始化 FastAPI + PostgreSQL (`pgvector`) + Alembic（含 10 张初赛表、3 张复赛预留表及 HNSW 向量索引）+ `docker-compose.yml`；完成配置驱动的可插拔 AI 适配层（DashScope ASR、`LLM_FAST`/`LLM_STRONG` OpenAI-compatible 兼容免费模型 `agnes`、高性能 Embedding 模型、阿里云 OSS）与 WebSocket 流式网关；`uv` + Python 3.12 运行 `pytest` **4/4 passed**。
- **液态玻璃组件库 (`packages/liquid_glass_ui/`)**：参考开源规范 `Qyin24/qyin-liquid-glass` 3.0.1（MIT 源码许可标注）移植至 Flutter Impeller，实现 `GlassPerformanceMode`（`high` / `balanced` / `eco`）与 5 个核心组件（`GlassCard`、`GlassNavBar`、`GlassSheet`、`GlassPill`、`GlassButton`）及弹簧物理参数。
- **Android 客户端 (`app/`)**：初始化 Flutter MVVM + Riverpod + Drift（离线缓存与弱网队列）+ GoRouter + Dio 骨架，内置 5 Tab 玻璃壳与页面骨架；完成 Kotlin 原生 `RecordingForegroundService`（`microphone` 前台服务 + WakeLock + 通知栏「没听懂」「重要」快捷按钮 + `MediaSessionCompat` 耳机按键 350ms 防抖单击/双击与震动反馈）。
- **代码仓库**：初始化 Git `main` 分支并推送至 `https://github.com/mindnext-ai/class-agent`。

## 仓库结构

| 目录 | 说明 |
| :--- | :--- |
| `server/` | Python FastAPI 后端（PostgreSQL + pgvector、阿里云 OSS、DashScope 双遍 ASR、可插拔 OpenAI-compatible LLM/Embedding 适配层） |
| `packages/liquid_glass_ui/` | 内部液态玻璃组件库（基于 `Qyin24/qyin-liquid-glass` 3.0 视觉与弹簧物理规范移植至 Flutter Impeller，含 `high` / `balanced` / `eco` 降级模式） |
| `app/` | Flutter Android 客户端（MVVM + Riverpod + Drift + GoRouter + Dio，含 Kotlin 前台录音服务与 `MediaSession` 耳机快捷打点） |
| `docs/` | 架构设计与联调文档 |

## 快速启动（Week 1 脚手架）

### 1. 后端服务 (`server/`)

```bash
cd server
cp .env.example .env
# 按需填入 DashScope / OSS / agnes LLM / Embedding 密钥
docker compose up --build
```

健康检查：`GET http://localhost:8000/api/v1/health`

本地运行测试（无 Docker 时）：

```bash
cd server
uv venv --python 3.12 .venv
uv pip install -e ".[dev]"
uv run pytest
```

### 2. 液态玻璃组件库 (`packages/liquid_glass_ui/`) & 客户端 (`app/`)

安装 Flutter SDK（`>=3.24.0`）后执行：

```bash
cd packages/liquid_glass_ui
flutter pub get
flutter analyze

cd ../../app
flutter pub get
dart run build_runner build --delete-conflicting-outputs
flutter analyze
```

### 3. 本地技能依赖

青音液态玻璃规范已克隆至本地技能目录（`qyin-liquid-glass`），仅作为视觉参数与动效设计参考，不随应用打包。

---

本仓库仅供学习研究，未经作者许可不得复制、商用或用于参赛。
