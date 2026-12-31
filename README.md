# Class Agent — 面向大学生的学习 Personal Agent

第二十届全国大学生软件创新大赛参赛工程。工程采用匿名化包名与标识（`com.classagent.app` / `class_agent`），不含学校、成员个人及外部仓库账号信息。

## 项目简介

Class Agent 是一款围绕大学课堂全生命周期设计的学习 Personal Agent，由原生 Android 客户端（Kotlin + Jetpack Compose）与 FastAPI 后端服务组成。它将**随堂录音转写、课程结构化知识库、混合向量检索（Hybrid RAG）、主动复习闭环与可撤销审计日志**打通在统一交互界面内，让 AI 助手真正做到「有据可查、有错可练、主动动作可撤销」。

## 核心功能

- **对话伴学与智能互动界面**：支持多轮流式对话、陪学启发模式（Study Mode）与费曼角色反转模式（Feynman Mode），按意图分流上下文并渲染 OpenUI / 数学公式 / 随堂测验交互卡片。
- **原文溯源跳听录音**：AI 回答下方自动关联课堂录音时间戳（如 `▷ 跳听录音 23:41 · 数据结构`），点击弹出液态玻璃音频播放器，支持 `MediaPlayer` / 中文 TTS 同步回放、时间轴跳转、逐字稿自动滚动高亮及围绕片段追问。
- **课表联动**：支持 `.ics` 课表导入、5 天/7 天视图切换、课程详情编辑与课堂一键录音。
- **课程空间**：按课程汇聚待办清单、知识点掌握度、章节进度、可缩放思维导图、课程笔记与课堂录音。
- **跨课程资料库**：统一浏览与检索笔记文档及课堂录音档案，新录入内容自动同步至后端 RAG 检索库。
- **遗忘曲线复习闭环**：结束录音后自动生成 3 道课后巩固题；答错题目按 `1天轮 → 3天轮 → 7天轮 → 已巩固` 排入持久化复习队列，在「动态」页展示待复习、已巩固与 7 日留存率并支持一键重练。
- **主动动作审计与一键撤销**：Agent 自动创建待办、新增课程、排入复习队列或生成课后测验时均写入审计日志，用户可在「动态」页查看「小研做了什么」并一键撤销回滚。
- **端侧 / 云端离线中文语音转写**：集成 `sherpa-onnx` + `Paraformer-zh` 与理工科拼音热词纠错，支持无网环境本地或私有化部署离线转写。

## 技术架构

| 层级 | 技术栈 |
| --- | --- |
| Android 客户端 | Kotlin、Jetpack Compose、Material 3、`PrismalAGSL` 液态玻璃组件、Tabler 矢量图标、Gradle |
| 后端服务 | Python、FastAPI、Uvicorn、SQLAlchemy (Async)、Pydantic v2、JWT Bearer 鉴权 |
| 混合检索（RAG） | SQLite FTS5（中文二元切词 BM25）+ 云端 Dense Embedding + RRF 融合排序与相关性门限 |
| 离线语音识别 | `sherpa-onnx` + `Paraformer-zh` + 拼音热词纠错 |
| 大模型调用 | OpenAI 兼容协议，支持 Flash / Pro 双模型池与流式 SSE 输出 |
| 降级策略 | 云端模型不可用时如实返回降级提示与重试入口，不在生产路径编造假数据 |

## 目录结构

```text
class-agent/
├── android-app/                  # 原生 Android (Kotlin + Jetpack Compose) 客户端
│   └── app/src/
│       ├── main/java/com/classagent/app/
│       │   ├── asr/              # 端侧离线语音识别引擎
│       │   ├── data/             # HTTP 客户端、本地 JSON 持久化、ICS 解析
│       │   ├── recording/        # 前台录音服务与事件总线
│       │   └── ui/               # 5-Tab 界面、播放器弹层、OpenUI/公式渲染与设计 Token
│       └── test/java/com/classagent/app/
├── server/                       # FastAPI 后端服务
│   ├── app/
│   │   ├── api/v1/               # auth / chat / courses / memory / rag / asr / sessions 等路由
│   │   ├── core/                 # 配置、数据库、JWT 安全鉴权、环境约束
│   │   ├── models/               # SQLAlchemy ORM 实体
│   │   ├── providers/            # LLM / Embedding / 离线 ASR 适配器与热词纠错
│   │   └── services/             # 人设构造、Hybrid RAG 存储与检索
│   └── tests/                    # pytest 接口与算法单元测试
├── docs/                         # 设计规范与完整更新日志
│   └── CHANGELOG.md              # 历史开发更新日志（自原 README 迁入）
└── scripts/                      # 辅助脚本与端到端审查工具
```

## 快速启动

### 1. 后端服务 (`server/`)

```bash
cd server
python -m venv .venv
# Windows PowerShell:
.\.venv\Scripts\Activate.ps1
# macOS / Linux:
# source .venv/bin/activate

pip install -e ".[dev]"
cp .env.example .env   # 按需填写数据库、JWT 密钥、LLM 与 Embedding 配置
uvicorn app.main:app --host 0.0.0.0 --port 8001 --reload
```

- 健康检查：`GET http://localhost:8001/api/v1/health`
- 鉴权方式：先调用 `POST /api/v1/auth/register`、`/login` 或 `/demo-login` 获取 `access_token`，再在 `/api/v1/agent/chat`、`/api/v1/agent/chat/stream`、`/api/v1/rag/*` 与 `/api/v1/asr/offline/transcribe` 请求头携带 `Authorization: Bearer <token>`。

### 2. Android 客户端 (`android-app/`)

```bash
cd android-app
# 构建 Slim Debug APK（不含端侧大体积语音模型）
.\gradlew.bat assembleSlimDebug --no-daemon
# 安装到已连接的模拟器或真机
adb install -r app\build\outputs\apk\slim\debug\app-slim-debug.apk
```

可在应用内设置页调整后端 API 地址。

## 测试方式

### 后端测试 (`pytest`)

```bash
cd server
.\.venv\Scripts\python.exe -m pytest -q
```

覆盖范围：Bearer 鉴权（401 未授权拦截与授权放行）、诚实降级响应、SQLite FTS5 + 向量混合检索、离线 ASR 热词纠错与指标计算、人设与记忆管理。

### Android 单元测试 (`JUnit`)

```bash
cd android-app
.\gradlew.bat testSlimDebugUnitTest --no-daemon
```

覆盖范围：设计规范对比度与触控目标审计（`DesignSpecAuditTest`）、公式与选择题解析（`MathAndQuizParserTest`）、热词纠错（`HotwordCorrectorTest`）、音频时间戳溯源与遗忘曲线状态机（`LearningLoopEngineTest`）。

## 文档

- 历史开发与迭代记录见 [docs/CHANGELOG.md](docs/CHANGELOG.md)。
- 详细架构与模块设计文档见 `docs/` 目录。
