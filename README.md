# Class Agent — 面向大学生的学习 Personal Agent

> **2027-01-01 修复候选版**　[11 项 P0、学习闭环与测试状态](docs/P0-and-learning-loop.md) · [后端迁移步骤](server/UPGRADE-P0.md)。共享演示登录已停用。替换容器前先备份并迁移旧索引。精简调试版已构建，Android 107 项 JVM 测试通过，真机验收待完成，历史版本说明以这两份变更记录为准。

第二十届全国大学生软件创新大赛参赛工程。工程采用匿名化包名与标识（`com.classagent.app` / `class_agent`），不含学校名称、参赛成员个人信息及外部仓库账号地址。

## 项目简介

Class Agent 是一款围绕大学课堂全生命周期设计的学习 Personal Agent，由原生 Android 客户端（Kotlin + Jetpack Compose + ViewModel + 五层自主 Agent）与 FastAPI 后端服务（多租户 Hybrid RAG + 离线/云端 ASR + 双模型池 LLM）组成。它将**随堂录音转写、课程知识库、混合向量检索、遗忘曲线复习闭环、五层自主规划与可撤销审计日志**整合为完整可落地的学习闭环。

## 架构总览

```text
Android (Compose + ViewModel + 5-Layer Agent)
   │  ui -> data -> domain.model
   │  HTTPS (BuildConfig.API_BASE_URL, cleartext disabled)
   ▼
Nginx TLSv1.2/1.3 (Let's Encrypt + HSTS + SSE streaming)
   │  127.0.0.1:8001
   ▼
FastAPI (HostAllowlist + CORS Allowlist + Fail-Fast JWT)
   ├── /api/v1/agent/chat & /stream  (Flash/Pro dual pool + honest fallback)
   ├── /api/v1/rag/*                 (user_id isolated SQLite FTS5 + Embedding + RRF)
   ├── /api/v1/asr/offline/*         (minimal /status + authenticated Paraformer-zh)
   └── /api/v1/{auth,courses,memory,sessions,health}
```

详细架构图、依赖关系、数据流时序与安全设计见 [docs/architecture-and-mvp-design.md](docs/architecture-and-mvp-design.md)。

## 真 Agent 能力清单

1. **感知层 (`agent/perception/`)**：端侧 SQLite 学习状态快照（掌握度 +0.25 / -0.35 / 每日衰减 3%）、时钟/行为/状态事件总线、2 小时合并与静默时段控制。
2. **执行层 (`agent/execution/`)**：10 个统一工具注册表、参数校验、权限分级（`delete_data` 禁止自主）、幂等键、0.8 置信度待确认门槛与写前快照撤销。
3. **决策层 (`agent/decision/`)**：五类结构化目标（复习/预习/作业/整理/测验）、强制一句话理由、JSON Schema 校验与规则引擎降级、预算控制（并行 ≤ 3、日动作 ≤ 10、日推送 ≤ 3）。
4. **验证层 (`agent/verification/`)**：断网本地队列与联网自动补执行、失败回滚与连续 2 次上报、冲突合并、复习效果追踪及周报统计。
5. **信任层 (`agent/trust/`)**：带理由可撤销审计时间线、三档主动度（安静/标准/放手）、一键暂停与恢复汇总。
6. **真实产品接线 (`agent/runtime/`)**：录音结束/失败管线、WorkManager 课表动态调度（过期 >2h 跳过）、答题/待办/笔记真实回调、受预算约束的系统通知栏深链、3 步首次启动引导与空状态设计。
7. **溯源与复习闭环**：AI 回答直跳录音时间戳播放器；课后自动生成 3 道巩固题并按 `1天 → 3天 → 7天` 排入遗忘曲线队列。

## 隐私与安全说明

- **传输安全**：强制 HTTPS，禁用明文 HTTP（`usesCleartextTraffic="false"`，无明文域名白名单），服务器地址由 `BuildConfig` 按构建变体注入。
- **鉴权与多租户隔离**：核心接口强制 JWT Bearer 鉴权；`JWT_SECRET_KEY` 仅从环境变量读取且启动 fail-fast；`CORS_ORIGINS` 采用显式域名白名单；RAG 检索、写入与删除严格按 `user_id` 隔离。
- **端侧透明控制**：设置页展示本月云端调用次数，支持一键导出本地数据摘要与一键清空全部学习数据。
- **无假数据承诺**：云端模型不可用时如实返回降级提示与重试按钮，不在生产路径返回伪造回复。

## 目录结构

```text
class-agent/
├── android-app/                      # 原生 Android (Kotlin + Jetpack Compose + ViewModel)
│   └── app/src/
│       ├── main/java/com/classagent/app/
│       │   ├── agent/                # 五层 True-Agent（perception / execution / decision / verification / trust / runtime）
│       │   ├── asr/                  # 端侧离线语音识别引擎
│       │   ├── data/                 # HTTPS API 客户端、本地持久化、ICS 解析
│       │   ├── domain/model/         # 纯领域模型（消除 data -> ui 反向依赖）
│       │   └── ui/                   # 拆分后的 5-Tab 界面与 ClassAgentViewModel（单文件 <= 662 行）
│       └── test/java/com/classagent/app/
├── server/                           # FastAPI 后端服务
│   ├── app/
│   │   ├── api/v1/                   # auth / chat / courses / memory / rag / asr / sessions / health
│   │   ├── core/                     # config（fail-fast 安全校验）/ security / env_lock / database
│   │   ├── providers/                # LLM / Embedding / 离线 ASR 适配器与热词纠错
│   │   └── services/                 # persona 与多租户 Hybrid RAG 存储
│   ├── deploy/nginx-class-agent.conf # Nginx TLSv1.2/1.3 反向代理配置模板
│   └── tests/                        # pytest 单元测试与隔离/边界验证
├── .github/workflows/ci.yml          # GitHub Actions CI（pytest + ktlint + unit test + build）
└── docs/
    ├── architecture-and-mvp-design.md
    └── CHANGELOG.md
```

## 快速启动与部署

### 1. 后端服务 (`server/`)

```bash
cd server
python -m venv .venv
.\.venv\Scripts\Activate.ps1       # macOS/Linux: source .venv/bin/activate
pip install -e ".[dev]"
cp .env.example .env               # 必填 JWT_SECRET_KEY (>=16 字符) 与 CORS_ORIGINS
uvicorn app.main:app --host 127.0.0.1 --port 8001
```

生产环境通过 `server/deploy/nginx-class-agent.conf` 终止 TLS（443 端口），将后端仅绑定至 `127.0.0.1:8001`，避免明文端口暴露公网。

### 2. Android 客户端 (`android-app/`)

```bash
cd android-app
# 可选通过 Gradle 属性覆盖 API 地址（仅接受 https://）：
# -PCLASS_AGENT_API_BASE_URL=https://api.example.com/api/v1
.\gradlew.bat assembleSlimDebug --console=plain
.\gradlew.bat assembleSlimRelease --console=plain   # 启用 R8 混淆与资源压缩
```

## 测试、静态检查与 CI

```bash
# 后端测试与覆盖率（pytest + pytest-cov）
cd server
.\.venv\Scripts\python.exe -m pytest --cov=app --cov-report=term-missing -q

# Android 静态检查、单元测试、JaCoCo 覆盖率与构建
cd android-app
.\gradlew.bat ktlintCheck testSlimDebugUnitTest jacocoTestReport assembleSlimDebug --console=plain
```

GitHub Actions 工作流（`.github/workflows/ci.yml`）会在每次推送至 `main` 或发起 Pull Request 时自动执行上述后端与 Android 门禁（使用 mock 环境变量，不包含任何真实密钥）。

## 文档

- [docs/architecture-and-mvp-design.md](docs/architecture-and-mvp-design.md) — 系统架构、五层 Agent、数据流与安全设计
- [docs/CHANGELOG.md](docs/CHANGELOG.md) — 完整历史开发更新日志
