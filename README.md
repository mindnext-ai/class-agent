# Class Agent — 面向大学生的学习 Personal Agent

第二十届全国大学生软件创新大赛（AI 赋能学习生产力）参赛工程。采用匿名化包名与工程标识（`com.classagent.app` / `class_agent`），不含学校与个人识别信息。

> 详细技术架构、数据库 Schema、REST/WS 协议与三周排期见 [architecture-and-mvp-design.md](docs/architecture-and-mvp-design.md)。

## 开发进展与更新日志（只增不减，最新在前）

> 本 README 遵循「只增不减，最新的在前，旧的在后」原则，所有后续更新均在最上方追加。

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
