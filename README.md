# Class Agent — 面向大学生的学习 Personal Agent

第二十届全国大学生软件创新大赛（AI 赋能学习生产力）参赛工程。采用匿名化包名与工程标识（`com.classagent.app` / `class_agent`），不含学校与个人识别信息。

> 详细技术架构、数据库 Schema、REST/WS 协议与三周排期见 [architecture-and-mvp-design.md](docs/architecture-and-mvp-design.md)。

## 开发进展与更新日志（只增不减，最新在前）

> 本 README 遵循「只增不减，最新的在前，旧的在后」原则，所有后续更新均在最上方追加。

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
