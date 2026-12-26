# 面向大学生的学习 Personal Agent — 技术架构与初赛实施设计文档

> **文档状态**：待评审确认（确认后启动 Week 1 工程脚手架搭建）
> **对应赛题**：第二十届全国大学生软件创新大赛 · AI 赋能学习生产力
> **计划书基准**：[项目计划书-学习Agent-AI赋能学习生产力.docx](file:///e:/Desktop/class-agent/项目计划书-学习Agent-AI赋能学习生产力.docx)（遵循匿名评审原则，代码、文档与包名不包含学校及参赛成员识别信息）
> **冲刺周期**：2026-12-27 ~ 2027-01-15（约 3 周）

---

## 1. 项目定位与初赛 MVP 范围切分

针对初赛计划书中「排期表范围」与「三周节奏描述」的差异，本方案在保证**完整闭环可演示**的前提下，严格控制 3 周工程风险，将功能划分为「初赛 MVP 必交付」与「复赛预留扩展」两层。

### 1.1 初赛 MVP（2027-01-15 前必须交付并可演示）

| 模块 | 必交付能力 | 关键验收指标 |
| :--- | :--- | :--- |
| **录音与双遍转写** | 课中阿里云百炼 DashScope `Paraformer` 实时流式识别；课后 `Paraformer-v2` 离线录音文件精转（词级时间戳 + 说话人分离 + 课程热词注入） | 实时字幕端到端延迟 < 1.5s；终稿带说话人与词级时间戳 |
| **实时信号与手动打点** | 规则关键词 + `LLM_FAST` 实时分类（重点/作业/考试/截止/提问/转折）；应用内大按钮、**锁屏通知栏快捷按钮**、**蓝牙/有线耳机媒体键**（单击=重要，双击=没听懂） | 锁屏与息屏状态可稳定录音并完成打点；低置信度标记高亮待确认 |
| **结构化学习记录** | 固定 JSON Schema 生成课程脉络、知识点清单、重点标记、作业与截止时间、课堂提问与参考线索、未解问题清单 | 服务端 Schema 校验与去重；支持局部人工编辑锁定 |
| **原文溯源 RAG 问答** | 基于本节课（可扩展至本课程）转写切片向量检索，强制附带 `segment_id` 与 `[start_ms, end_ms]` 时间戳引用，点击直跳录音原句播放 | 检索不到依据或低于阈值时明确回答「本节课未涉及」，拒绝编造 |
| **误差可检查、可修正闭环** | 转写文本、信号标记类型、知识点归类全部开放编辑；前端乐观更新，后端异步重算受影响片段向量并局部刷新记录 | 用户修改处写入 `is_user_edited=true`，后续问答与笔记即时一致 |
| **轻量 Agent 主动服务** | 课表手动录入 + `.ics` 课表导入（预留 OCR 入口）；待办提取后经用户确认写入系统日历（`device_calendar`）；客户端本地定时通知（`flutter_local_notifications` + `workmanager`）拉取课前提醒与每日简报；`AgentActionLog` 审计日志支持一键撤销与分项开关 | 每次日历写入/排期提醒均有日志记录且可一键撤销 |
| **热词自动抽取** | 课程设置支持上传大纲/课件 PDF 或粘贴文本，LLM 一键抽取课程专有名词、公式读法、教师姓名并同步至 DashScope 热词表 | 抽取结果可人工增删改后再同步生效 |
| **模拟实时演示模式** | 内置「音频导入 / 模拟实时流演示模式」：将预录 WAV/MP3 按 1x 真实语速分帧推送至流式 WS，完整复现课中字幕滚动与打点 | 用于录屏与现场答辩，可控、可复现 |
| **自研液态玻璃组件库** | 独立内部 Package `packages/liquid_glass_ui`，以开源项目 `Qyin24/qyin-liquid-glass`（青音液态玻璃 / OriginOS 7 风格）为视觉与动效规范并移植至 Flutter Impeller（含开源来源标注），包含 `GlassCard`、`GlassNavBar`、`GlassSheet`、`GlassPill`、`GlassButton` 及高性能/节能降级开关 | 中端 Android 真机滑动帧率稳定，低端机可一键降级 |
| **公网 HTTPS/WSS 部署** | 云服务器 + 域名 + 阿里云 OSS + Docker Compose，全程 HTTPS/WSS；轻量 JWT 多用户注册/登录（含演示一键登录），数据按 `user_id` 隔离 | 公网直连稳定可用，支持单节课全链路一键删除 |

### 1.2 复赛预留（初赛仅留数据表/字段与 UI 入口占位）

- **互动测验卡片与过关解锁**（如 5 题对 4 题解锁下一知识点）
- **可视化演示动画**（知识脉络图动画、代码执行分步动画、公式推导步骤卡）
- **苏格拉底式分步辅导**
- **遗忘曲线复习排期与掌握度模型**（初赛 UI 仅展示「复赛解锁 / 敬请期待」入口，DB 保留扩展表结构）
- **多节课聚合课程知识图谱与期末复习提纲**
- **课表拍照截图 OCR / 视觉识别一键导入**

---

## 2. Monorepo 仓库结构

采用单仓库 Monorepo 管理前后端、组件库与文档，便于前后端联调、契约同步与统一版本管理：

```text
class-agent/
├── app/                              # Flutter Android 客户端（MVVM + Riverpod + Drift）
│   ├── android/                      # Kotlin 原生：Foreground Service、WakeLock、MediaSession
│   ├── lib/
│   │   ├── core/                     # 网络(Dio/WS)、鉴权、路由(GoRouter)、日志、隐私工具
│   │   ├── data/                     # Drift SQLite 数据库、DTO、Repository、离线同步队列
│   │   ├── features/
│   │   │   ├── auth/                 # 登录、注册、演示一键登录
│   │   │   ├── courses/              # 课程管理、.ics 导入、热词抽取、OCR 占位
│   │   │   ├── recording/            # 课中录音、实时字幕、时间轴打点、锁屏/耳机交互
│   │   │   ├── transcript/           # 双遍对齐终稿浏览、音频同步回听、编辑修正
│   │   │   ├── notes/                # 结构化学习记录、知识点卡片、局部编辑
│   │   │   ├── qa/                   # 原文溯源 RAG 问答、时间戳跳转回听
│   │   │   ├── todos/                # 待办清单、系统日历同步与撤销
│   │   │   ├── agent/                # 每日简报、主动服务开关、AgentActionLog 审计日志
│   │   │   └── demo/                 # 预录音频 1x 模拟实时流演示控制台
│   │   └── main.dart
│   └── pubspec.yaml
├── packages/
│   └── liquid_glass_ui/              # 独立内部液态玻璃组件库 Package
│       ├── lib/
│       │   ├── src/
│       │   │   ├── theme/            # 玻璃主题 Token、色彩、模糊半径与 GlassPerformanceMode
│       │   │   ├── painters/         # 折射高光描边 CustomPainter / 轻量 FragmentShader
│       │   │   └── widgets/          # GlassCard / GlassNavBar / GlassSheet / GlassPill / GlassButton
│       │   └── liquid_glass_ui.dart
│       ├── shaders/                  # 可选轻量 GLSL 片段着色器
│       └── pubspec.yaml
├── server/                           # Python FastAPI 后端
│   ├── app/
│   │   ├── api/v1/                   # REST 路由（auth / courses / sessions / notes / qa / todos / agent）
│   │   ├── ws/                       # WebSocket 实时音频流与字幕/信号推送
│   │   ├── services/                 # 核心业务编排（双遍对齐、纠错、记录生成、RAG、修正闭环、ICS 解析）
│   │   ├── providers/                # 可插拔 AI 适配层（DashScope ASR、OpenAI-compatible LLM/Embedding、OSS）
│   │   ├── models/                   # SQLAlchemy ORM 模型 + Pydantic Schema
│   │   ├── workers/                  # 异步后台任务（Pass 2 精转、局部重向量化、热词同步）
│   │   ├── core/                     # 配置(pydantic-settings)、JWT 鉴权、日志、异常
│   │   └── main.py
│   ├── alembic/                      # PostgreSQL 数据库迁移脚本
│   ├── tests/                        # 单元测试与 API 集成测试
│   ├── docker-compose.yml            # PostgreSQL(pgvector) + FastAPI + Worker + Nginx
│   ├── Dockerfile
│   ├── .env.example                  # 配置模板（不含真实密钥）
│   └── pyproject.toml
├── docs/
│   ├── architecture-and-mvp-design.md  # 本文档
│   └── api-contract.md                 # （后续生成）详细 OpenAPI 与联调说明
└── 项目计划书-学习Agent-AI赋能学习生产力.docx
```

---

## 3. 系统总体架构与可插拔 AI 适配层

### 3.1 总体架构图

```mermaid
flowchart TD
    subgraph Client["Android 客户端 (Flutter + MVVM)"]
        UI["业务页面与液态玻璃 UI (liquid_glass_ui)"]
        VM["Riverpod ViewModel / StateNotifier"]
        DB["Drift SQLite (离线缓存 + 上传/修改队列)"]
        Native["Kotlin 原生层 (ForegroundService / WakeLock / MediaSession)"]
        Notify["本地通知与定时任务 (local_notifications / workmanager / device_calendar)"]
        UI --> VM
        VM --> DB
        VM --> Native
        VM --> Notify
    end

    subgraph Edge["公网入口层"]
        Nginx["Nginx (TLS 1.3 HTTPS / WSS 反向代理)"]
    end

    subgraph Backend["FastAPI 后端服务 (Docker Compose)"]
        API["REST API (/api/v1/*)"]
        WS["WebSocket Gateway (/ws/sessions/{id}/stream)"]
        Svc["业务编排层 (对齐 / 纠错 / 记录 / RAG / 修正闭环 / Agent 日志)"]
        Worker["异步任务 Worker (Pass 2 精转 / 重向量化 / 热词同步)"]
        Adapter["配置驱动 AI 适配层 (providers/*)"]
        API --> Svc
        WS --> Svc
        Svc --> Worker
        Svc --> Adapter
        Worker --> Adapter
    end

    subgraph Storage["数据与存储层"]
        PG["PostgreSQL + pgvector (关系数据 + HNSW 向量索引)"]
        OSS["阿里云 OSS (录音分片、合成音频、课件 PDF)"]
    end

    subgraph AI["外部 AI 服务 (可随时热切换)"]
        ASR["阿里云百炼 DashScope (Paraformer 流式 + Paraformer-v2 离线)"]
        LLMF["LLM_FAST (OpenAI-compatible，初赛默认免费模型 agnes)"]
        LLMS["LLM_STRONG (OpenAI-compatible，初赛默认免费模型 agnes)"]
        EMB["EMBEDDING (高性能 OpenAI-compatible / DashScope 向量模型)"]
    end

    VM -->|"HTTPS REST (JWT)"| Nginx
    VM -->|"WSS 16kHz PCM + JSON"| Nginx
    VM -.->|"直传签名 URL (分片断点续传)"| OSS
    Nginx --> API
    Nginx --> WS
    Svc --> PG
    Worker --> PG
    Svc --> OSS
    Worker --> OSS
    Adapter --> ASR
    Adapter --> LLMF
    Adapter --> LLMS
    Adapter --> EMB
```

### 3.2 配置驱动的可插拔 AI 适配层

由于初赛阶段大模型尚待根据实测效果与额度灵活切换（默认先接入免费模型 `agnes`），后端将 AI 能力严格抽象为 **4 个独立角色接口**，业务代码绝不直接耦合任何厂商 SDK：

| 角色 | 环境变量前缀 | 用途 | 接口契约 | 初始默认建议 |
| :--- | :--- | :--- | :--- | :--- |
| **ASR** | `ASR_*` | 课中流式识别、课后离线精转、热词表管理 | `ASRStreamProvider`、`ASROfflineProvider`、`HotwordProvider` | DashScope (`paraformer-realtime-v2` + `paraformer-v2`) |
| **LLM_FAST** | `LLM_FAST_*` | 课中实时信号分类、课后约束纠错、热词抽取、每日简报摘要 | OpenAI-compatible `/chat/completions` | 免费模型 `agnes`（可切换 `qwen-turbo` / `deepseek-chat` 等） |
| **LLM_STRONG** | `LLM_STRONG_*` | 课后结构化学习记录生成、RAG 原文溯源回答、局部记录刷新 | OpenAI-compatible `/chat/completions`（支持 JSON 模式与重试修复） | 免费模型 `agnes`（可切换 `qwen-plus` / `deepseek-v3` 等） |
| **EMBEDDING** | `EMBEDDING_*` | 转写切片向量化、RAG 查询向量化 | OpenAI-compatible `/embeddings`（支持批处理） | 高性能中文向量模型（如 `BAAI/bge-m3` / `text-embedding-v3` / `text-embedding-v4`，按实测检索效果选定） |

`.env.example` 核心配置字段示例：

```env
# ASR (DashScope)
ASR_PROVIDER=dashscope
ASR_API_KEY=your_dashscope_key
ASR_REALTIME_MODEL=paraformer-realtime-v2
ASR_OFFLINE_MODEL=paraformer-v2

# LLM - Fast role (realtime signal classification / correction)
LLM_FAST_BASE_URL=https://your-agnes-or-openai-endpoint/v1
LLM_FAST_API_KEY=your_key
LLM_FAST_MODEL=agnes
LLM_FAST_TIMEOUT_SEC=20

# LLM - Strong role (structured notes / RAG QA)
LLM_STRONG_BASE_URL=https://your-agnes-or-openai-endpoint/v1
LLM_STRONG_API_KEY=your_key
LLM_STRONG_MODEL=agnes
LLM_STRONG_TIMEOUT_SEC=60

# Embedding (best-performing model, dim must match pgvector schema/index)
EMBEDDING_BASE_URL=https://your-embedding-endpoint/v1
EMBEDDING_API_KEY=your_key
EMBEDDING_MODEL=text-embedding-v3
EMBEDDING_DIM=1024
```

**向量模型切换安全机制**：
- `transcript_segments` 表每条记录同步保存 `embedding_model` 与 `embedding_dim`。
- RAG 检索时只查询与当前激活 `EMBEDDING_MODEL` 一致的向量，避免不同向量空间混检。
- 若切换向量模型且维度变化，提供管理脚本/接口 `POST /api/v1/admin/reindex-embeddings`（或迁移脚本）按批次重建索引，保证可无痛切换性能更好的模型。

---

## 4. 核心 AI 流水线与数据一致性设计

### 4.1 双遍转写 + 时间戳锚点对齐 + 修正闭环时序

```mermaid
sequenceDiagram
    autonumber
    participant App as "Android 客户端"
    participant WS as "FastAPI WS 网关"
    participant OSS as "阿里云 OSS"
    participant ASR as "DashScope ASR"
    participant W as "Async Worker"
    participant LLM as "LLM_FAST / LLM_STRONG"
    participant PG as "PostgreSQL + pgvector"

    Note over App,PG: 阶段一：Pass 1 课中实时记录（或 1x 演示流）
    App->>WS: "WSS 上行 16kHz PCM 分帧 + 音频偏移 offset_ms"
    WS->>ASR: "转发流式音频（附 course.dashscope_hotword_id）"
    ASR-->>WS: "中间/稳定句识别结果 [start_ms, end_ms]"
    WS->>PG: "写入 pass1 临时分句"
    WS-->>App: "下行实时字幕帧 (seq, start_ms, end_ms, text)"
    WS->>LLM: "句末触发：规则关键词 + LLM_FAST 信号分类"
    LLM-->>WS: "信号类型 / 置信度 / 触发原因"
    WS->>PG: "写入 signal_markers (锚点: [start_ms, end_ms])"
    WS-->>App: "下行实时信号标记帧"
    App->>WS: "用户/通知栏/耳机手动打点 (offset_ms, type)"
    WS->>PG: "写入 manual signal_markers"

    Note over App,PG: 阶段二：Pass 2 课后精转与时间区间对齐
    App->>OSS: "分片断点续传完整录音（或上传演示音频）"
    App->>WS: "调用 REST /sessions/{id}/finalize"
    WS->>W: "入队 Pass 2 异步任务"
    W->>OSS: "生成限时签名 URL（供 DashScope 拉取）"
    W->>ASR: "提交 Paraformer-v2 异步任务（说话人分离 + 词级时间戳）"
    ASR-->>W: "返回精转结果 + word timestamps"
    W->>LLM: "LLM_FAST 约束纠错（仅改同音字/术语，保留原意）"
    W->>PG: "替换正式 transcript_segments，按 [start_ms, end_ms] 重映射所有标记"
    W->>LLM: "LLM_STRONG 基于精转稿与标记生成结构化学习记录（Schema 校验）"
    W->>PG: "写入 study_notes + 抽取待办 todos(status=pending_confirm)"
    W->>PG: "切片计算 Embedding 并写入 pgvector"
    W-->>App: "状态置为 ready，推送刷新信号 / 轮询完成"

    Note over App,PG: 阶段三：用户可检查、可修正闭环
    App->>WS: "乐观更新后 PATCH 转写段 / 信号标记 / 知识点"
    WS->>PG: "revision+1, is_user_edited=true"
    WS->>W: "异步任务：仅对受影响切片重算 Embedding + 局部刷新对应笔记模块"
    W->>PG: "更新向量与非人工锁定字段，保持问答与笔记一致"
```

### 4.2 关键算法与工程规则

1. **时间戳区间为唯一锚点**：
   - 严禁把任何标记、高亮、提问引用绑定在文本字符下标或 Pass 1 的 `segment_id` 上。
   - Pass 1 和 Pass 2 均以**相对本节课录音起点的毫秒区间 `[start_ms, end_ms]`** 对齐。
   - 重映射算法：对于每个既有 `signal_marker` `[m_start, m_end]`，在 Pass 2 正式 `transcript_segments` 中查找**时间重叠度（IoU / overlap_ms）最大**的分句作为 `target_segment_id`；若某标记为单点（如手动点击时 `m_start == m_end`），取包含 `m_start` 或最近邻的分句。
   - 保留 `source = manual | ai_pass1 | ai_pass2` 与 `confidence`：人工标记永不被 Pass 2 覆盖；`ai_pass1` 低置信度标记在 Pass 2 复核后更新或标为 `needs_review=true` 待用户一键确认/删除。

2. **约束纠错防篡改**：
   - `LLM_FAST` 纠错提示词严格限定：**只允许修正同音错字、课程热词表中的专有名词与标点断句**，禁止删减口语要点或改写老师原话。
   - 若纠错后与原句编辑距离异常过大（如变化 > 25% 且非热词替换），回退为原句并标记 `needs_review=true`，把人工核对成本降到最低。

3. **结构化学习记录生成与强校验**：
   - 使用 JSON Schema 强校验输出结构：`timeline_outline`（课程脉络）、`knowledge_points`（知识点清单，每条必须附 `segment_ids` 与 `[start_ms, end_ms]`）、`key_highlights`、`assignments`（作业内容 + 解析出的截止时间）、`exam_hints`（考试范围/提示原文呈现，严禁做预测性承诺）、`class_questions`（课堂提问与参考线索）、`unresolved_items`（未解问题）。
   - 免费模型 `agnes` 若出现 JSON 格式错误或字段缺失：自动执行 1 次 JSON 修复重试；仍失败则降级保留已校验分块并标记部分重试按钮，绝不直接报 500 丢弃结果。

4. **原文溯源 RAG 防幻觉**：
   - 检索范围默认锁定当前 `session_id`（用户可切换为整个 `course_id`）。
   - 检索策略：pgvector 余弦相似度 Top-K（默认 `K=6`）+ 关键词命中加权（避免专有名词漏召回）。
   - 若最高相似度低于阈值 `RAG_MIN_SCORE`（默认如 `0.35`，上线后按实测微调），直接短路返回：「本节课未涉及该内容，你可以尝试切换到全课程检索或检查相关录音片段。」，不调用 LLM 生成。
   - 生成时强制要求 LLM 以 JSON 格式输出 `answer` + `citations: [{segment_id, start_ms, end_ms, quote}]`；服务端二次校验返回的 `segment_id` 是否真实存在于检索集合中，过滤虚构引用。

5. **修正闭环与人工编辑锁**：
   - 每次人工编辑转写文本、`signal_marker` 或 `study_notes` 模块时，记录 `revision + 1`、`is_user_edited = true` 与 `updated_at`。
   - 异步修正任务只重新 Embedding 被修改的 `segment_id` 及其相邻上下文（按 `chunk` 聚合时仅更新受影响分块），并只局部重生成受影响的 `study_notes` 子区块（如修改了含「作业」的片段，仅重算 `assignments` 与关联 `todos`），**绝不覆盖用户手动锁定（`is_user_edited=true`）的笔记字段**。

6. **音频模拟实时流演示模式**：
   - 复用正式的 `/ws/sessions/{id}/stream` 协议，仅在客户端 `DemoStreamController` 将本地预录音频解码为 `16kHz / 16bit / mono PCM`，按每 `100ms` 一帧（3200 bytes）通过 `Timer` 精准 1x 推流。
   - Session 记录 `is_demo = true` 便于评测数据隔离；答辩和录制演示视频时无需现场喊话，结果 100% 可控可复现。

---

## 5. 数据模型设计

### 5.1 服务端核心表（PostgreSQL 16 + pgvector）

所有用户业务表均包含 `user_id` 并强制在查询层做租户隔离，支撑「默认仅本人可见、一键删除」。

| 表名 | 核心字段与类型 | 索引 / 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `users` | `id (UUID PK)`, `email/username (UNIQUE)`, `password_hash`, `display_name`, `is_demo (BOOL)`, `created_at` | `UNIQUE(username)` | JWT 多用户账号 |
| `courses` | `id (UUID PK)`, `user_id (FK)`, `name`, `teacher_name`, `location`, `schedule_json (JSONB)`, `semester`, `dashscope_hotword_id`, `hotwords_json (JSONB)`, `created_at` | `INDEX(user_id)` | 课程、课表时段（支持 `.ics` 导入）、热词表 |
| `sessions` | `id (UUID PK)`, `user_id (FK)`, `course_id (FK NULLABLE)`, `title`, `status (recording\|uploading\|processing\|ready\|failed)`, `is_demo (BOOL)`, `audio_oss_key`, `duration_ms (INT)`, `pass1_done`, `pass2_done`, `error_message`, `recorded_at`, `created_at` | `INDEX(user_id, course_id, recorded_at DESC)` | 单节课堂记录主表 |
| `transcript_segments` | `id (UUID PK)`, `session_id (FK CASCADE)`, `user_id (FK)`, `pass_type (pass1\|pass2)`, `seq (INT)`, `speaker_id`, `start_ms (INT)`, `end_ms (INT)`, `raw_text`, `corrected_text`, `confidence (FLOAT)`, `needs_review (BOOL)`, `is_user_edited (BOOL)`, `revision (INT)`, `embedding (vector(EMBEDDING_DIM))`, `embedding_model`, `word_timestamps (JSONB)` | `INDEX(session_id, start_ms)`, `HNSW(embedding vector_cosine_ops)` | 转写分句 + 词级时间戳 + 向量索引 |
| `signal_markers` | `id (UUID PK)`, `session_id (FK CASCADE)`, `user_id (FK)`, `segment_id (FK NULLABLE)`, `start_ms (INT)`, `end_ms (INT)`, `signal_type (emphasis\|assignment\|exam_hint\|deadline\|question\|transition\|confused\|important)`, `source (manual\|ai_pass1\|ai_pass2)`, `summary`, `confidence (FLOAT)`, `status (active\|needs_review\|dismissed)`, `is_user_edited (BOOL)`, `created_at` | `INDEX(session_id, start_ms)`, `INDEX(session_id, signal_type)` | 实时/精转/手动信号标记（时间戳锚点） |
| `study_notes` | `id (UUID PK)`, `session_id (UUID UNIQUE FK CASCADE)`, `user_id (FK)`, `schema_version`, `outline_json (JSONB)`, `knowledge_points_json (JSONB)`, `highlights_json (JSONB)`, `assignments_json (JSONB)`, `exam_hints_json (JSONB)`, `questions_json (JSONB)`, `unresolved_json (JSONB)`, `locked_sections (JSONB)`, `revision (INT)`, `updated_at` | `UNIQUE(session_id)` | 结构化学习记录（按分区记录人工锁） |
| `todos` | `id (UUID PK)`, `user_id (FK)`, `course_id (FK NULLABLE)`, `session_id (FK NULLABLE)`, `source_segment_id (FK NULLABLE)`, `title`, `description`, `todo_type (assignment\|exam\|review\|custom)`, `due_at (TIMESTAMPTZ)`, `status (pending_confirm\|active\|completed\|cancelled)`, `calendar_event_id (TEXT NULLABLE)`, `is_user_edited (BOOL)`, `created_at` | `INDEX(user_id, status, due_at)` | 待办与系统日历映射 |
| `qa_messages` | `id (UUID PK)`, `user_id (FK)`, `scope_type (session\|course)`, `scope_id (UUID)`, `role (user\|assistant)`, `content`, `citations_json (JSONB)`, `has_grounding (BOOL)`, `created_at` | `INDEX(scope_type, scope_id, created_at)` | 原文溯源问答历史 |
| `agent_action_logs` | `id (UUID PK)`, `user_id (FK)`, `action_type (calendar_write\|daily_brief\|class_reminder\|todo_extract\|hotword_sync)`, `target_type`, `target_id`, `payload_json (JSONB)`, `status (executed\|undone\|failed)`, `undone_at`, `created_at` | `INDEX(user_id, created_at DESC)` | Agent 主动行为审计与一键撤销 |
| `user_agent_settings` | `user_id (UUID PK FK)`, `enable_class_reminder (BOOL)`, `reminder_lead_minutes (INT)`, `enable_daily_brief (BOOL)`, `daily_brief_time (TIME)`, `enable_auto_todo_prompt (BOOL)`, `auto_calendar_write (BOOL DEFAULT FALSE)` | PK `user_id` | 主动服务分项授权开关 |

**复赛预留扩展表（初赛建表占位，不开发复杂逻辑）**：
- `learning_units`（互动学习单元：讲解、可视化演示脚本、测验题库与解析 JSON）
- `flashcards`（知识点闪卡、SM-2/FSRS 间隔重复字段：`ease_factor`、`interval_days`、`next_review_at`）
- `mastery_records`（知识点掌握度评估与作答历史）

### 5.2 客户端本地离线缓存表（Drift SQLite）

为保证弱网/无网课室下录音不丢失、课后可离线浏览、编辑可重放：

| Drift 表名 | 职责 |
| :--- | :--- |
| `local_sessions` | 缓存课堂列表、录音本地文件路径、上传/处理状态、同步版本号 |
| `local_segments` | 离线缓存 `transcript_segments`（不含向量），供课后离线查看与检索 |
| `local_markers` | 离线缓存时间轴信号标记（含课中无网手动打点本地优先落库） |
| `pending_upload_chunks` | 录音分片断点续传队列（`session_id`, `chunk_index`, `file_path`, `sha256`, `uploaded`） |
| `pending_mutations` | 弱网下的编辑修正/打点操作重放队列（`method`, `endpoint`, `body_json`, `retry_count`） |

---

## 6. REST API 与 WebSocket 协议契约

### 6.1 核心 REST 端点（前缀 `/api/v1`，除登录注册外均需 `Authorization: Bearer <JWT>`）

| 模块 | 方法与路径 | 说明 |
| :--- | :--- | :--- |
| **Auth** | `POST /auth/register` / `POST /auth/login` / `POST /auth/demo-login` / `GET /auth/me` | 注册、登录、演示账号一键登录、用户信息 |
| **Courses** | `GET/POST /courses`, `PATCH/DELETE /courses/{id}` | 课程 CRUD（含课表时间段） |
| **课表导入** | `POST /courses/import-ics` | 上传 `.ics` 文件解析批量创建/更新课程与日程 |
| **热词管理** | `POST /courses/{id}/hotwords/extract` | 上传 PDF 大纲/课件或传入文本，LLM 抽取热词候选 |
| **热词同步** | `PUT /courses/{id}/hotwords` | 保存人工确认后的热词表并同步至 DashScope |
| **Sessions** | `GET/POST /sessions`, `GET /sessions/{id}`, `DELETE /sessions/{id}` | `DELETE` 执行**全链路删除**（DB + pgvector + OSS 音频） |
| **分片上传** | `POST /sessions/{id}/upload-init`, `POST /sessions/{id}/upload-urls`, `POST /sessions/{id}/finalize` | 获取 OSS 预签名分片上传 URL，完成后触发 Pass 2 精转 |
| **任务状态** | `GET /sessions/{id}/status` | 查询 Pass 2 精转/对齐/笔记生成进度与阶段 |
| **转写与修正** | `GET /sessions/{id}/transcript`, `PATCH /segments/{seg_id}` | 浏览分句与修正文本（触发异步重向量化 + 局部刷新） |
| **信号标记** | `GET /sessions/{id}/markers`, `POST /sessions/{id}/markers`, `PATCH/DELETE /markers/{marker_id}` | 增删改标记、确认低置信度标记 |
| **学习记录** | `GET /sessions/{id}/notes`, `PATCH /sessions/{id}/notes/{section}` | 查看/编辑结构化记录并写入人工编辑锁 |
| **溯源问答** | `POST /qa/ask`, `GET /qa/history` | 原文溯源 RAG 问答，返回 `answer` + `citations` |
| **待办日历** | `GET /todos`, `POST /todos`, `PATCH /todos/{id}`, `POST /todos/{id}/calendar-sync` | 待办确认/完成、记录系统日历事件 ID |
| **Agent 服务** | `GET /agent/daily-brief`, `GET/PATCH /agent/settings`, `GET /agent/action-logs`, `POST /agent/action-logs/{id}/undo` | 每日简报聚合、分项授权开关、审计日志与一键撤销 |
| **运维/切换** | `POST /admin/reindex-embeddings` | 切换 Embedding 模型后安全重建向量索引 |

### 6.2 实时 WebSocket 协议：`/ws/sessions/{session_id}/stream?token=<JWT>&last_seq=<N>`

**上行帧（Client → Server）**：
- **二进制帧**：原始音频分片（`16kHz / 16bit / mono PCM`，推荐每 `100ms` 一帧，约 `3200 bytes`）。
- **JSON 控制帧**：
  - `{"type": "start", "course_id": "...", "sample_rate": 16000, "is_demo": false}`
  - `{"type": "manual_marker", "client_id": "uuid", "signal_type": "confused|important", "offset_ms": 124500}`
  - `{"type": "ping", "offset_ms": 125000}`
  - `{"type": "stop"}`

**下行帧（Server → Client）**：
- `{"type": "ready", "session_id": "...", "resumed_from_seq": 0}`
- `{"type": "subtitle", "seq": 12, "is_final": true, "start_ms": 120100, "end_ms": 124800, "text": "下周五之前提交实验报告二"}`
- `{"type": "signal", "seq": 13, "marker_id": "...", "signal_type": "deadline", "start_ms": 120100, "end_ms": 124800, "confidence": 0.96, "summary": "下周五提交实验报告二", "source": "ai_pass1"}`
- `{"type": "marker_ack", "client_id": "uuid", "marker_id": "...", "status": "saved"}`
- `{"type": "pong"}`
- `{"type": "error", "code": "...", "message": "...", "recoverable": true}`

**断线重连**：客户端维护本地 `last_seq` 与小容量音频环形缓冲（如 5s）；弱网重连时携带 `last_seq`，服务端补发遗漏的 `subtitle`/`signal` 帧，避免字幕与打点丢失。

---

## 7. Flutter Android 客户端技术设计

### 7.1 架构分层（MVVM）

- **View (`widgets` / `pages`)**：仅负责 UI 渲染、手势与液态玻璃表现，零业务逻辑。
- **ViewModel (`Riverpod AsyncNotifier / Notifier`)**：管理页面状态、录音机状态机、乐观更新与错误提示。
- **Repository (`data/repositories`)**：封装「先写本地 Drift → 后台同步远端 Dio/WS」策略，屏蔽网络波动。
- **Service / Platform Channel**：音频采集、OSS 分片上传、原生 Foreground Service / MediaSession、系统日历与通知。

核心依赖建议：`flutter_riverpod`、`riverpod_annotation`、`drift`、`sqlite3_flutter_libs`、`go_router`、`dio`、`web_socket_channel`、`just_audio`（精确毫秒级 Seek 回听）、`record` 或原生 `AudioRecord` PCM 流、`flutter_local_notifications`、`workmanager`、`device_calendar`、`file_picker`。

### 7.2 自研液态玻璃组件库（`packages/liquid_glass_ui`）

- **视觉与动效规范来源**：采用开源项目 [Qyin24/qyin-liquid-glass](https://github.com/Qyin24/qyin-liquid-glass)（青音液态玻璃 / OriginOS 7 风格液态玻璃 AI 设计 Skill）作为视觉与交互规范基准，将其多层光影折射、局部保护、按压/阻尼拖动/松手回弹与图标跟随物理动效移植到 Flutter（Impeller + `BackdropFilter` + `CustomPainter`/GLSL Fragment Shader）实现，并在 `packages/liquid_glass_ui/README.md` 及文档中明确标注开源来源与许可证（满足计划书 2.4 节合规要求）。
  - *落地衔接*：Week 1 启动 `packages/liquid_glass_ui` 实现前，先拉取/安装 `qyin-liquid-glass` Skill 或直接读取其 `SKILL.md` 与参考规范文件，确保 Flutter 移植版的光影参数与物理曲线一致。
- **核心组件清单**：
  - `GlassCard`：内容卡片（支持高光内描边、柔光渐变、轻微环境投影）。
  - `GlassNavBar`：底部悬浮胶囊导航栏（随页面切换平滑过渡）。
  - `GlassSheet`：底部弹出面板（确认低置信度标记、新建待办、编辑转写）。
  - `GlassPill`：状态与关键信号彩色标签（重点/作业/考试/没听懂/重要）。
  - `GlassButton`：主次操作按钮（录音大按钮、快捷打点按钮、触感反馈）。
- **渲染与性能控制（Impeller 优先）**：
  - 使用 `RepaintBoundary` 隔离动态背景与静态玻璃卡片，避免整页重绘。
  - 同一视口内叠加的 `BackdropFilter` 严格限制在 3~4 层以内，列表项优先使用「半透明多段渐变 + `CustomPainter` 折射高光描边」替代逐项模糊。
  - 内置 `GlassPerformanceMode` 三档枚举（`high` 全模糊+高光着色器 / `balanced` 默认关键层模糊 / `eco` 纯半透明无模糊降级），在设置页开放切换并支持低电量/帧率监测自动提示降级。

### 7.3 Android 原生交互与隐私合规

1. **锁屏后台持续录音**：
   - Kotlin `RecordingForegroundService`（声明 `foregroundServiceType="microphone"`）+ `PARTIAL_WAKE_LOCK` + 常驻不可划掉通知栏。
   - 通知栏实时显示录音时长与状态（满足隐私合规「常驻录音状态指示」），并附带两个 Action 按钮：**「没听懂」**、**「重要」**，锁屏无需解锁即可一键打点。
2. **耳机快捷标记（`MediaSession`）**：
   - 录音期间激活自定义 `MediaSessionCompat`，注册 `onMediaButtonEvent` 监听蓝牙/有线耳机的 `KEYCODE_MEDIA_PLAY_PAUSE` / `KEYCODE_HEADSETHOOK`。
   - 状态机防抖判定：**单击（350ms 内无第二次）→ 标记「重要」并短震 1 次**；**双击 → 标记「没听懂」并短震 2 次**。
   - 通过静音占位 `AudioFocus` 或仅在录音前台服务存活时接管媒体键，退出录音后立即释放 `MediaSession` 与音频焦点，避免影响用户后续听歌。
3. **本地主动提醒与系统日历**：
   - `workmanager` 周期任务（兼顾 Android Doze，每 15 分钟~数小时按需）+ App 打开时立即拉取 `/agent/daily-brief` 与当日课程。
   - 结合 `flutter_local_notifications` 调度精确的**课前提醒**与**每日晨间简报**本地通知。
   - 用户点击「写入日历」后通过 `device_calendar` 创建系统事件，并将返回的 `calendar_event_id` 回传后端写入 `todos` 与 `agent_action_logs`；撤销时客户端调用 `deleteEvent(calendar_event_id)` 并通知后端置为 `undone`。
4. **隐私与合规**：
   - 首次点击录音弹出明确告知弹窗（音频用途、云端加密传输、默认仅本人可见、建议征得教师同意）。
   - 录音详情页提供「一键删除本节课全部数据」二次确认弹窗，同步清理本地音频、Drift 记录、OSS 文件、PostgreSQL 行与 pgvector 向量。

---

## 8. 三周冲刺排期、团队分工与风险控制

### 8.1 三周冲刺排期（2026-12-27 ~ 2027-01-15）

| 阶段 | 时间 | 核心交付任务 | 里程碑验收标准 |
| :--- | :--- | :--- | :--- |
| **Week 1：底座与实时链路** | 12/27 ~ 01/02 | Monorepo 脚手架、`server/` Docker Compose + 公网 HTTPS/WSS 部署（含 JWT 与 OSS）；`packages/liquid_glass_ui` 核心 5 组件与性能开关；Flutter 录音 ForegroundService + 通知栏/耳机打点 + DashScope 实时流式字幕联调 | 公网环境下手机锁屏可连续录音 30 分钟不掉线，屏幕实时出字幕并能用耳机/通知栏打点 |
| **Week 2：精转闭环与轻量主动** | 01/03 ~ 01/09 | 分片断点续传至 OSS；Pass 2 `Paraformer-v2` 精转 + 约束纠错 + `[start_ms, end_ms]` 标记重映射；`LLM_STRONG` 结构化学习记录生成；待办提取 + `device_calendar` 写入/撤销 + `.ics` 课表导入 + 每日简报与 `AgentActionLog` | 录制一节真实课程后，自动生成精转稿、重映射信号标记与学习记录，作业可写入并撤销系统日历 |
| **Week 3：溯源问答、演示打磨与材料** | 01/10 ~ 01/15 | 原文溯源 RAG 问答与时间戳回听跳转；编辑修正闭环（乐观更新 + 单段重向量化 + 局部刷新）；PDF 热词抽取与同步；**预录音频 1x 模拟实时流演示模式**；真机性能/功耗测试、演示视频录制与初赛材料定稿 | 全链路无阻断 Bug，录制 3~5 分钟高质量演示视频，产出一份可测量的误差与延迟评测记录 |

### 8.2 团队分工建议（对应计划书角色）

| 角色 | 主要负责范围 |
| :--- | :--- |
| **队长（架构 / 后端 / AI）** | `server/` 全栈架构、公网部署、DashScope 双遍 ASR 与热词同步、可插拔 LLM/Embedding 适配层、时间戳对齐、RAG 与修正闭环、接口契约与进度统筹 |
| **队员一（Android 客户端 / UI）** | `packages/liquid_glass_ui`、Flutter MVVM 骨架与 Drift 离线缓存、录音 ForegroundService + `MediaSession` 耳机打点、`device_calendar` 与本地通知、各核心页面交互 |
| **队员二（材料 / 演示 / 评测）** | `.ics`/真实课堂样本收集与人工标注集（信号标记召回率/准确率基准）、热词增强前后字错率对比测试、演示音频与视频脚本制作、初赛材料与文档整理 |
| **队员三（如有：测试 / 质量）** | 弱网断线重连与断点续传边界测试、国产手机后台保活兼容性记录、`agnes` 免费模型 JSON 异常与延迟压测、液态玻璃帧率采样 |

### 8.3 关键风险清单与对策

| 风险 | 影响 | 应对措施 |
| :--- | :--- | :--- |
| **国产 Android（MIUI/ColorOS/OriginOS）杀后台** | 锁屏录音中途中断 | 前台服务 + WakeLock + 引导页提供一键跳转「电池优化忽略 / 自启动白名单」；本地边录边落盘，即使进程被杀重启后可恢复音频文件走 Pass 2 |
| **免费模型 `agnes` 速率限制或 JSON 格式漂移** | 学习记录生成失败或信号分类卡顿 | 适配层内置指数退避重试 + JSON 修复二次提示 + 按分区容错降级；实时流信号分类设超时（如 3s），超时仅保留规则引擎结果不阻塞字幕 |
| **OSS 签名 URL 过期导致 Pass 2 精转失败** | 课后精转任务报错 | 提交 DashScope 离线任务时签名有效期设为 `6h`（足够队列等待与拉取），失败支持一键重新签名重试 |
| **耳机媒体键与音乐 App 冲突或机型差异** | 单击/双击失效或误放歌 | 仅在录音活跃期间持有 `MediaSession`，退出立即释放；同步保留**锁屏通知栏大按钮**作为 100% 稳定兜底方案 |
| **低端机 `BackdropFilter` 掉帧发热** | 演示观感变差 | 严格限制模糊层数 + `RepaintBoundary` + 内置 `GlassPerformanceMode` 一键切换至 `eco` 模式 |
| **Embedding 模型中途更换导致向量空间错乱** | RAG 检索失效 | 向量列绑定 `embedding_model` 字段，检索时强制过滤匹配模型，并提供 `POST /admin/reindex-embeddings` 全量重建接口 |

---

## 9. 下一步确认项

文档评审通过后，将立即按顺序启动 Week 1 工程脚手架：
1. 初始化 `server/`（FastAPI + SQLAlchemy + Alembic + pgvector `docker-compose.yml` + 配置驱动 AI 适配层 `.env.example`）。
2. 初始化 `packages/liquid_glass_ui/`（先拉取/参考 `Qyin24/qyin-liquid-glass` 视觉与动效规范，再搭建基础主题 Token、`GlassPerformanceMode`、开源声明 README 与 5 个核心液态玻璃组件）。
3. 初始化 `app/`（Flutter Android MVVM + Riverpod + Drift + GoRouter + Dio 骨架，配置 Kotlin 原生录音服务与 `MediaSession` 通道）。
