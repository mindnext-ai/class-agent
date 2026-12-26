# liquid_glass_ui

Class Agent 内部液态玻璃组件库（Flutter / Impeller 实现）。

## 开源规范来源与许可声明

本组件库的视觉材质参数（磨砂/水晶连续插值、柔和/微光/晶莹三档反光、局部保护策略）、性能降档分级与弹簧物理曲线（角频率 `ω` / 阻尼比 `ζ`、非线性拖动位移）移植自开源项目：

- **项目**：[Qyin24/qyin-liquid-glass](https://github.com/Qyin24/qyin-liquid-glass)（青音液态玻璃 3.0.1）
- **组件源码许可**：MIT License (`LICENSE-MIT`, Copyright (c) 2026 Qyin24)；仓库根目录同时包含 GPL-3.0 `LICENSE` 说明。

> 说明：仅移植其公开的设计参数与交互物理模型至 Flutter Dart 代码，未打包其离线工作台或预览素材。

## 性能模式 (`GlassPerformanceMode`)

对应 `qyin-liquid-glass` 的 `high` / `standard` / `light` 画质档位：

| 模式 | 对应档位 | 渲染策略 |
| :--- | :--- | :--- |
| `GlassPerformanceMode.high` | `high` 极致 | 完整 `BackdropFilter` 高斯模糊 + 多层折射高光描边 + 弹簧形变 |
| `GlassPerformanceMode.balanced` | `standard` 均衡（默认） | 仅关键容器启用适度 `BackdropFilter`，列表卡片采用半透明渐变 + 高光描边 |
| `GlassPerformanceMode.eco` | `light` 轻量 | 关闭实时 `BackdropFilter` 模糊，保留轮廓高光、底色衬底与触点反馈 |

## 核心组件

- `GlassCard`：内容容器（默认 `material = 0.82` 磨砂偏通透，`RepaintBoundary` 隔离重绘）
- `GlassNavBar`：底部悬浮胶囊导航栏（弹簧切换高亮指示片）
- `GlassSheet`：底部弹出面板（拖拽手柄 + 玻璃背景）
- `GlassPill`：彩色信号标签（重点 / 作业 / 考试 / 截止 / 提问 / 没听懂 / 重要）
- `GlassButton`：主次操作按钮（阻尼按压缩放 + 松手弹簧回弹 + 可选触感反馈）
