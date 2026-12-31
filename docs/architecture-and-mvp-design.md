# Class Agent — 系统架构与五层 True-Agent 设计文档

> **文档状态**：与当前代码实现一致（Phase 3 工程质量收尾版本）
> **匿名口径**：不包含学校名称、参赛成员个人信息及外部仓库账号地址；包名统一为 `com.classagent.app` / `class_agent`。

---

## 1. 系统总体架构

Class Agent 由**原生 Android 客户端（Kotlin + Jetpack Compose + ViewModel + 五层自主 Agent）**与**FastAPI 后端服务（多租户 SQLite Hybrid RAG + JWT 鉴权 + 离线/云端 ASR + 双模型池 LLM）**构成，全链路通过 Nginx TLS 反向代理以 **HTTPS** 通信。

```mermaid
flowchart TB
    subgraph Android["Android 客户端 (Kotlin + Jetpack Compose)"]
        UI["UI 层 (ui/*)\n5-Tab 壳 + PrismalAGSL 液态玻璃\nClassAgentComposeApp (682 行)"]
        VM["状态层 (ClassAgentViewModel)\nStateFlow<ClassAgentUiState>"]
        DOM["领域模型 (domain/model/*)\nCourseHub / ChatEntry / Soul / ReviewQueue"]
        subgraph Agent["五层 True-Agent 引擎 (agent/*)"]
            L1["1. 感知层 (perception)\n学习状态快照 + SQLite 持久化 + 事件总线"]
            L2["2. 执行层 (execution)\n10 工具注册表 + 权限/幂等/前置快照撤销"]
            L3["3. 决策层 (decision)\nLLM JSON 规划 + Schema 校验/规则降级 + 3/10/3 预算"]
            L4["4. 验证层 (verification)\n离线队列补执行 + 事务回滚 + 效果追踪 + 周报"]
            L5["5. 信任层 (trust)\n三档主动度 + 一键暂停 + 带理由审计时间线"]
        end
        RT["端侧接线层 (agent/runtime/*)\n录音管线 / WorkManager 时钟调度 / 系统通知 / 引导与隐私"]
        DATA["数据层 (data/*)\nClassAgentApiClient (BuildConfig HTTPS) + AgentLocalStore + ICS"]
        ASR_LOCAL["端侧离线 ASR (asr/*)\nsherpa-onnx Paraformer-zh + 拼音热词纠错"]
    end

    subgraph Edge["TLS 边缘接入"]
        NGX["Nginx Reverse Proxy\nLet's Encrypt TLSv1.2/1.3 + HSTS\nHTTP 301 → HTTPS | SSE 无缓冲 | 60MB 上传"]
    end

    subgraph Server["FastAPI 后端 (server/)"]
        API["REST / SSE 路由 (api/v1/*)\nauth / agent/chat / rag / asr / courses / memory / sessions"]
        SEC["安全中间件\nHostAllowlistMiddleware + CORS 白名单 + Fail-Fast JWT"]
        RAG["多租户 Hybrid RAG (services/rag_store.py)\nSQLite FTS5 BM25 + 云端 Embedding + RRF\n按 user_id 严格隔离"]
        AI["AI 适配层 (providers/*)\nFlash/Pro 双模型池 + 诚实降级 + 离线 Paraformer-zh"]
    end

    UI --> VM
    UI --> DOM
    VM --> DOM
    UI --> Agent
    RT --> L1
    RT --> L5
    L5 --> L3
    L3 --> L2
    L3 --> L4
    UI --> DATA
    DATA --> DOM
    DATA -- "HTTPS (TLS)" --> NGX
    NGX -- "127.0.0.1:8001" --> SEC
    SEC --> API
    API --> RAG
    API --> AI
    ASR_LOCAL -. "无网本地直转" .-> RT
```

### 严格依赖方向

- `ui -> data -> domain.model`（已消除全部 `data -> ui` 反向依赖）。
- `agent/*` 独立成包，仅通过 `AgentWorkspaceGateway` 接口回调工作区状态。
- `ClassAgentComposeApp.kt` 由原 3,953 行拆分为职责清晰的 10 个模块，单文件均 ≤ 662 行：
  - `ClassAgentComposeApp.kt`（682 行）：导航壳、抽屉联动、ViewModel 接入
  - `ClassAgentViewModel.kt`（215 行）：`StateFlow<ClassAgentUiState>` 单一状态源
  - `ClassAgentRuntimeState.kt`（269 行）：五层 Agent 运行时绑定、自动持久化、RAG 同步、网络恢复补执行
  - `ChatTabView.kt`（368 行）：对话流 `LazyColumn` 与测验批改/掌握度闭环
  - `ChatBubblesView.kt`（662 行）：气泡、主动卡片、输入栏、录音状态条
  - `ClassAgentTabsRouter.kt`（376 行）：课表、课程、资料、动态四页路由与行为事件发射
  - `ClassAgentChromeView.kt`（624 行）：顶部浮动栏、学习模式弹出菜单、底部 5-Tab 液态玻璃 Dock
  - `ClassAgentDialogsAndMenus.kt`（533 行）：设置覆层、附件菜单、模态框、首启引导、音频溯源播放器
  - `RecordingSessionHost.kt`（552 行）：录音归档、端侧/云端转写管线、撤销回滚、流式对话调度
  - `SettingsAndProfileView.kt`（558 行）：设置页、灵魂与记忆、动作日志与隐私导出/删除

---

## 2. 五层 True-Agent 架构

| 层级 | 核心类与模块 | 关键机制 |
| :--- | :--- | :--- |
| **第一层：感知** | `PerceptionModels.kt`、`AgentSqliteStore.kt` | 学习状态快照（掌握度 0–1：答对 +0.25、答错 -0.35、每日衰减 3%）、测验正确率、临近作业、到期复习数；时钟/行为/状态事件 2 小时合并，上课时段与 23:00–07:00 静默记录不打扰。 |
| **第二层：执行** | `AgentToolModels.kt`、`AgentToolRegistry.kt` | 10 个统一注册工具（`create_todo`、`update_todo`、`schedule_review`、`generate_quiz`、`summarize_recording`、`extract_assignments`、`update_mastery`、`send_notification`、`modify_schedule`、`delete_data`）；参数校验、权限分级（`delete_data` 永远禁止自主执行）、幂等键去重、0.8 抽取置信度门槛、写前快照支持撤销回滚。 |
| **第三层：决策** | `AgentDecisionModels.kt`、`AgentPlanner.kt` | 输出限定五类结构化目标（复习/预习/作业/整理/测验），每目标必须附带引用具体数据的「一句话理由」；2–5 步工具计划经 `PlanSchemaValidator` 校验，失败重试 1 次后再降级至规则引擎；预算上限：并行目标 ≤ 3、每日主动动作 ≤ 10、每日推送 ≤ 3。 |
| **第四层：验证** | `AgentVerifier.kt` | 断网本地队列与网络恢复自动补执行；工具失败事务回滚，连续失败 2 次上报用户；数据冲突合并；复习目标效果追踪；周报统计（动作数、撤销率、达成率、打开率）及预算自适应。 |
| **第五层：信任** | `AgentTrustModels.kt`、`FeedTabView.kt` | 审计时间线展示时间、动作、理由、结果与一键撤销；三档主动度（安静 / 标准 / 放手，默认标准）；一键暂停开关（暂停期间只感知记录不行动，恢复时汇总决策）。 |

---

## 3. 端侧数据流与实时接线

```mermaid
sequenceDiagram
    participant User as 用户 / 课表 / 录音服务
    participant RT as AgentRuntime (WorkManager / Pipeline)
    participant Bus as AgentEventBus (SQLite)
    participant Plan as AgentPlanner + Budget
    participant Tool as AgentToolRegistry
    participant UI as 动态页审计 / 系统通知栏

    User->>RT: 录音结束并转写（或课前30m / 答题 / 待办变更）
    RT->>Bus: 发布事件（2h 合并 + 静默时段判断）
    Bus->>Plan: 学习状态快照 + 触发事件
    Plan->>Plan: LLM 规划 -> JSON 校验 -> 失败降级规则引擎
    Plan->>Tool: 按自主度与预算执行（低置信度转待确认）
    Tool->>Tool: 写前记录快照 + 幂等键检查
    Tool->>UI: 写入带理由审计日志 + 受预算约束系统通知
    User->>UI: 点击「撤销」
    UI->>Tool: 按前置快照精确回滚数据
```

---

## 4. 安全与隐私设计

- **全链路 HTTPS**：Android `usesCleartextTraffic="false"`，`network_security_config.xml` 关闭明文白名单；后端地址通过 `BuildConfig.API_BASE_URL` 注入，源码不含服务器 IP 与明文 `http://` 默认地址；`normalizeHttpsBaseUrl()` 拒绝非 `https://` 地址。
- **启动 Fail-Fast 安全校验**：`Settings.validate_security()` 强制 `JWT_SECRET_KEY` 由环境变量注入（长度 ≥ 16 且禁止占位符），禁止 `CORS_ORIGINS` 在携带凭据时使用 `"*"`。
- **多租户隔离**：`/api/v1/agent/chat`、`/api/v1/agent/chat/stream`、`/api/v1/rag/*`、`/api/v1/asr/offline/transcribe` 全部要求 Bearer JWT；SQLite RAG 表按 `user_id` 列与键前缀双重隔离，跨用户无法检索、统计或删除他人文档。
- **最小暴露面**：公开端点 `/api/v1/asr/offline/status` 仅返回 `{"ready": bool}`，不泄露模型路径、线程数或引擎实现细节。
- **端侧隐私边界**：设置页展示本月云端调用次数，支持一键导出摘要与一键清空全部本地学习数据；无假数据兜底，模型不可用时如实返回降级提示。

---

## 5. 构建、质量门禁与部署

- **构建与混淆**：`release` 构建启用 R8 代码混淆与资源压缩（`proguard-rules.pro` 保留 ViewModel、WorkManager/Room `WorkDatabase_Impl`、PrismalAGSL 与 sherpa-onnx JNI 类）；4 个头像动画已转为 148/168px 动态 WebP（总量 776.4 KB ≤ 800 KB）。
- **静态检查与 CI**：`.github/workflows/ci.yml` 在 `push` / `pull_request` 时自动运行后端 `pytest --cov=app`（使用 mock 环境变量，不含真实密钥）以及 Android `ktlintCheck testSlimDebugUnitTest assembleSlimDebug`。
- **部署拓扑**：FastAPI Uvicorn 仅监听 `127.0.0.1:8001`（由 systemd 管理），外部流量统一经 Nginx TLSv1.2/1.3 反向代理（配置模板见 `server/deploy/nginx-class-agent.conf`），SSL 证书通过 `acme.sh` 自动签发与续期。
