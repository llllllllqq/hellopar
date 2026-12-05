# par2 Android GUI · 总体方案

> 状态：草案 v2（按“零本地依赖、全部走 GitHub Actions”修订）
> 日期：2026-12-05
> 上游：[Parchive/par2cmdline v2.0.0](https://github.com/Parchive/par2cmdline/releases/tag/v2.0.0)（2026-11-21 发布）
> 关联：[02-CI 流水线](02-ci-pipeline.md) · [03-知识与模块](03-knowledge-system.md)

> **2026-12-05 slim-fork 更新**：上游 `tests/`、`man/`、`cmake/toolchains/`、
> `CMakePresets.json` 和全部 `build-check-*`/`build-push`/`build-release`
> 工作流已从 fork 删除；`native-host` job 不再存在。当前验证由
> `ci-fast`（knowledge + arm64 APK）和 `ci-device`（两个 E2E + 上游 par2
> 交叉校验）承担。下文保留最初的完整设计，作为历史依据；以 README 和
> `AGENTS.md` 为准。
>
> 初始验收 A1「上游 ctest 78/78」不再适用，替代为：**APK 仅含
> `arm64-v8a`、无 x86_64、16KB 对齐**；设备验证见 `docs/rounds/001-m1-engine.md`。

---

## 0. 结论

1. **做一个 GitHub fork，而不是重写 par2**：在 `Parchive/par2cmdline` 的 v2.0.0 上做 **additive-only** 分支，上游 `src/`、`include/`、`cmake/`、`tests/` 一律不改；新增 `android/`、`jni/`、`.agents/`、`docs/`、`scripts/`、CI。
2. **直接链 libpar2，不做 CLI 套壳**：v2.0.0 提供 `Par2Creator` / `Par2Verifier` / `Par2Observer` / `Cancel`，可以在 JNI 里进程内调用，拿到分阶段进度、逐文件结果、错误与警告，并能可靠取消；不需要解析 `par2` 的 stdout。
3. **Android 侧 Kotlin + Jetpack Compose**，单 Activity、MVVM；v1 目标分发是 **GitHub Releases**（F-Droid 暂缓），存储走“所有文件访问”，同时用 `StorageBackend` 接口为将来的 SAF 工作区模式留口。
4. **零本地工具链**：本地不装 SDK/NDK/CMake/Gradle/模拟器，不跑构建与测试；所有编译、单测、仪器测试、截图、打包、发布都在 GitHub Actions。AI 只做源码编辑、`git`/`gh` 操作、读日志与产物。
5. **把 appine 的知识闭环搬过来，并把约束机械化**：`AGENTS.md` + `.agents/MODULES.md` + `maps/` + `decisions/` + 四个技能；用 CI 的 `knowledge-lint`/`commit-lint` 检查体积、标题、行号引用、提交决策块，防止 AI 把“记忆”写成过期文档。

---

## 1. 目标、非目标与验收

### 1.1 v1 范围

- **创建**：选多个文件 → 设冗余度/块大小 → 生成 `.par2` 索引与卷文件。
- **校验**：选 `.par2`（自动发现同目录卷文件）→ 显示集合信息、逐文件状态、缺块/可用恢复块。
- **修复**：在校验结果上确认 → 重建缺失/损坏文件 → 可选回读校验 → 列出备份文件。
- **运行体验**：分阶段进度（加载/哈希/扫描/构造/求解/处理/回读/写入）、逐文件状态、速度/ETA、取消、保持屏幕常亮。
- **历史与日志**：会话记录、结果、可导出诊断日志。
- **设置**：线程数、内存上限、语言、主题、存储模式说明。
- **语言**：中文/英文；深色/浅色；无网络权限、无统计、无遥测。

### 1.2 非目标（v1 明确不做）

- PAR1 创建/修复（上游支持，但 GUI 不暴露）。
- 云盘/网络传输、定时任务、多设备同步。
- Windows/macOS 桌面端。
- 加密、压缩、文件浏览器。
- Google Play 首发（见 §3.4；若要上 Play，M2 增加 SAF 工作区模式）。

### 1.3 可观测的“完成”标准

| 编号 | 验收项 | 判定方式（CI） |
|---|---|---|
| A1 | 上游测试全绿 | `ctest` 78/78（v2.0.0 当前数量） |
| A2 | APK 可构建 | `assembleDebug` 产出 APK，含 `arm64-v8a` + `x86_64`，16KB 页对齐 |
| A3 | 端到端可用 | 模拟器上：64MB 文件 → 10% 冗余创建 → 校验通过 → 翻坏 1 字节 → 校验失败 → 修复 → 校验通过 |
| A4 | 与上游兼容 | App 产物用主机 `par2 verify` 通过；主机 `par2 create` 的产物 App 能校验/修复 |
| A5 | 取消干净 | 取消创建后无残留 `.par2`；取消修复后无半成品（in-place 除外，需提示） |
| A6 | 进程死亡可恢复 | 杀进程后重开：能识别未完成会话，提示继续/清理 |
| A7 | 文件名安全 | 中文、空格、emoji、超长名、`..` 路径均按预期处理 |
| A8 | 无网络 | Manifest 无 `INTERNET` 权限；CI 检查 |
| A9 | 反馈速度 | fast lane p50 ≤ 10 分钟；device lane ≤ 25 分钟 |

---

## 2. 四个硬约束（它们决定了架构）

### 2.1 GPL 传染性

par2cmdline 是 **GPL-2.0（或更高版本）**。把 libpar2 链进 APK 属于衍生作品，**整个 App 必须 GPL**，发布时必须提供对应源码，不能闭源。

- 本仓库：`GPL-2.0-or-later`，根目录保留上游 `COPYING`，新增 `NOTICE` 说明 App 部分与上游关系。
- 不接受“只把 App 闭源、libpar2 单独开源”的做法；JNI 链接不构成隔离。
- 若你未来想闭源，只能换实现（clean-room PAR2），成本是另一个项目。

### 2.2 上游 v2.0.0 很新

v2.0.0 把 par2 库化（`libpar2` + observer + cancel），正好适合 GUI；但它发布仅两周，API 可能微调。

- **pin 死 v2.0.0**，fork 保持 additive-only；升级是一次独立 PR，必须重跑 A1–A4。
- 我们的 JNI 只依赖 `include/par2/libpar2.h` 的公开契约；不碰 `src/` 内部。
- CI 每周检查 upstream 新 tag，开 issue 而不是自动升级。

### 2.3 Android 存储与后台限制

- par2 需要**真实路径**：随机读写、同目录创建卷文件、重命名、目录扫描。
- SAF 给的是 `content://` URI，不是路径；`MANAGE_EXTERNAL_STORAGE` 才有真实路径，但 Google Play 对该权限有严格审核。
- 长时间任务受前台服务类型/时长、Doze、省电策略影响。

→ v1 选择：**GitHub Releases + 所有文件访问**（暂不做 Play/F-Droid），把 SAF 作为第二阶段（§3.4）。

### 2.4 零本地依赖（本次新增的硬约束）

- 本地只允许：源码编辑、`git`、`gh`、纯文本检索、标准库 Python 文本校验（不装包）。
- **禁止**：安装或运行 SDK、NDK、CMake、Gradle、模拟器、Docker、任何构建/测试工具链。
- 所有“它真的能跑吗”的答案必须来自 **GitHub Actions 的 run URL、日志、截图、APK 产物**；没有 run URL 就不许说“通过”。
- 代价：反馈从秒级变成 5–25 分钟；用 fast lane、缓存、并行、截图产物、细粒度场景测试来抵消（见 02）。

> **可行性预研（已清理）**：在你提出“零本地依赖”之前，我临时验证过两件事：上游 v2.0.0 在主机 `ctest` **78/78 通过**；NDK r28c 下 `arm64-v8a` 能编出约 13MB 的 `libpar2.a`。相关 2.4GB 工具链与 74MB 构建目录已删除，后台任务已终止。M0 会在 Actions 里重新验证，之后**一律以 CI 为准**。

---

## 3. 技术路线

### 3.1 总体结构

```text
┌──────────────────────────────────────────────┐
│ android/  Kotlin + Compose                    │
│  UI ── ViewModel ── domain（状态机/错误映射） │
│                    └── Par2Engine (interface) │
│  service（前台服务/通知/唤醒锁）              │
│  storage（所有文件访问 / 会话工作区 / 历史）  │
└──────────────────────┬───────────────────────┘
                       │ JNI（阻塞调用 + 回调）
┌──────────────────────▼───────────────────────┐
│ jni/  C++                                     │
│  Par2Native（JNI 入口/句柄/取消）             │
│  ObserverBridge（Par2Observer → Java 回调）   │
│  facade（选项/结果/路径校验）                 │
└──────────────────────┬───────────────────────┘
                       │ 静态链接
┌──────────────────────▼───────────────────────┐
│ 上游 par2cmdline v2.0.0（read-only）          │
│  libpar2：Par2Creator / Par2Verifier          │
│           Par2Observer / Cancel               │
└──────────────────────────────────────────────┘
```

### 3.2 关键决策

| ID | 决策 | 选择 | 理由 / 代价 |
|---|---|---|---|
| D1 | 与上游关系 | GitHub fork + additive-only | 保留历史和许可证关系，上游修复可直接 merge；代价是仓库根目录有大量上游文件，用 AGENTS/maps 约束阅读范围 |
| D2 | 集成方式 | JNI 进程内链 `libpar2` | 有结构化进度/错误/取消，无 CLI 解析；代价是要维护 C++ 桥 |
| D3 | JNI 调用模型 | 后台线程阻塞调用 + 全局“当前操作”句柄 | v1 单任务，简单可靠；多任务队列留到 v2 |
| D4 | 存储 | v1 所有文件访问 + `StorageBackend` 抽象 | 真实路径，par2 无需改造；代价是 Play 审核风险，SAF 后置 |
| D5 | 会话工作区 | App 外部私有目录 `sessions/<uuid>/` | 日志/清单/临时文件不污染用户目录；卸载即清理 |
| D6 | 长任务 | 前台服务 + 通知 + `PARTIAL_WAKE_LOCK` | 用户可取消、可看进度；需处理 Android 14/15 FGS 限制 |
| D7 | UI | Compose + 单 Activity + MVVM | 状态驱动，适合 AI 生成与截图测试；代价是可访问性要专门测 |
| D8 | ABI/SDK | `arm64-v8a` + `x86_64`，minSdk 26，target 36 | 只做 64 位，避免 32 位大文件/内存坑；16KB 页对齐 |
| D9 | 构建/测试 | 全部 GitHub Actions | 满足零本地依赖；代价是迭代慢、依赖 CI 稳定性 |
| D10 | 知识管理 | appine 式 `.agents/` + CI 机械门禁 | 让 AI 先读摘要、按需读源码、决策进 commit；代价是维护地图 |
| D11 | 发布 | tag → 签名 APK + GitHub Release | Play/F-Droid 暂缓；GPL 源码随 Release |
| D12 | 错误呈现 | 原生错误码 → Kotlin sealed class → 本地化文案 | 原生只给机器码/英文日志；用户看到可操作建议 |

### 3.3 与上游的 fork 规则（D1）

**允许新增/修改的路径**（CI 的 `upstream-diff` 检查）：

```text
AGENTS.md  README.md  COPYING  NOTICE
.agents/**  android/**  jni/**  patches/**  scripts/**  docs/**
metadata/**  gradle/**  gradlew  gradlew.bat
settings.gradle.kts  build.gradle.kts  gradle.properties
.github/workflows/ci-*.yml
.github/workflows/runner-probe.yml
.github/workflows/release.yml
.github/workflows/nightly.yml
```

**禁止改动**：`src/**`、`include/**`、`cmake/**`、`libs/**`、`man/**`、`tests/**`、根 `CMakeLists.txt`。

- 如果确实需要上游补丁：放 `patches/<issue>-<slug>.patch`，在 commit 决策块里写 `WHY/ALT/RISK`，并优先向上游提 PR；合并上游新版本时先删补丁再验证。
- 同步上游：`git fetch upstream && git merge upstream/main`；CI 每周跑 `upstream-sync`，只报告不自动改。
- 构建分层（不改上游 CMake）：

```text
android/build.gradle.kts
  externalNativeBuild.cmake.path = ../jni/CMakeLists.txt
jni/CMakeLists.txt（独立 CMake 工程）
  set(PAR2_BUILD_TOOL OFF / PAR2_BUILD_TESTS OFF / PAR2_INSTALL OFF)
  add_subdirectory(${REPO_ROOT} par2-upstream)   # 上游 CMake，作为子工程
  add_library(par2jni SHARED bridge/*.cpp facade/*.cpp)
  target_link_libraries(par2jni PRIVATE par2::par2)
```

> M0 的第一个 spike 就是验证 `add_subdirectory(父目录)` 可行；若 CMake 拒绝，退路是 `ExternalProject_Add` 或在 `jni/` 里维护一份上游源文件清单（仍不改上游文件）。

### 3.4 存储模型（D4/D5）

**v1：所有文件访问（`MANAGE_EXTERNAL_STORAGE`）**

- Android 11+：引导用户到“所有文件访问”设置页；`Environment.isExternalStorageManager()` 检查。
- Android 8–9：`READ/WRITE_EXTERNAL_STORAGE` 运行时权限 + 真实路径。
- Android 10（API 29）：`requestLegacyExternalStorage=true`；Android 11+ 改用 `MANAGE_EXTERNAL_STORAGE`。
- 语义：用户选真实文件/目录，`par2` 直接读写；输出默认与源文件同目录，卷文件名由 libpar2 决定。

**会话工作区（无论哪种存储模式都保留）**

```text
<externalFilesDir>/sessions/<uuid>/
  session.json      # 操作、输入、选项、状态、结果、版本
  app.log           # 结构化日志（可导出）
  staging/          # 仅 SAF 模式：导入/导出中转
  backups/          # 可选：统一存放修复备份（若用户选择）
```

**`StorageBackend` 接口**（为 SAF 留口，不在 v1 实现 SAF）：

```kotlin
interface StorageBackend {
    suspend fun prepare(inputs: List<InputRef>, options: OpOptions): PreparedSet
    suspend fun publish(result: OpResult): PublishResult
    suspend fun cleanup(session: SessionId, policy: CleanupPolicy)
}
```

- `AllFilesBackend`：路径即真实路径，`prepare` 基本是空操作。
- `SafWorkspaceBackend`（v2）：导入到 `staging/input`，处理完导出到用户选的 tree；必须做**双倍空间**预检与“复制进度”。
- 绝不动用户文件：只删除本 App 创建的临时文件/卷文件；`par2` 自己重命名的损坏文件通过 `GetBackupFiles()` 列出，由用户确认后删除。

**为什么 v1 不直接做 SAF**：par2 的创建/修复需要在同目录生成多个文件、重命名、扫描目录；SAF 没有“目录内按名创建”的原子语义，硬做会变成大量 `DocumentFile` 胶水，且大文件复制成本高。先把真实路径跑通，再决定是否为 Play 做 SAF 模式。

### 3.5 JNI 契约（D2/D3）

**线程模型（v1）**

- Kotlin 在 `Dispatchers.IO` 调用 `nativeRun...`，该调用阻塞到操作结束；同一进程同时只允许一个操作（前台服务保证）。
- 原生侧用互斥锁保存“当前句柄”；`nativeCancel()` 可从主线程调用，内部调用 `Par2Creator/Verifier::Cancel()`（上游保证线程安全）。
- 操作结束、句柄销毁后清空“当前句柄”；`Cancel` 后必须 `ClearCancel` 才能复用（由封装层保证）。

**Observer 回调**

- C++ `ObserverBridge : par2::Par2Observer`，在每个回调里 `AttachCurrentThread`，调用 Java 对象，清除 Java 异常，必要时 `DetachCurrentThread`。
- `OnProgress` 每阶段最多 1000 次（permille），频率可控；`OnFile`/`OnFileDone` 按文件数；`OnDetail` 默认关闭（`vbNone`）。
- 回调必须快速返回；UI 侧用 `MutableStateFlow` 合并到 ~60Hz，不在回调里做磁盘/数据库操作。
- 字符串：C++ UTF-8 `std::string` → `byte[]` → Kotlin `String(bytes, UTF_8)`，避开 JNI Modified UTF-8 对 emoji/代理对的坑。
- 结果：`int` 结果码 + 一个 `NativeSummary` 对象（少量字段），逐文件结果走回调；不把 JSON 塞进 JNI。

**Kotlin 接口（示意）**

```kotlin
interface Par2Engine {
    suspend fun create(req: CreateRequest, onEvent: (EngineEvent) -> Unit): OpResult
    suspend fun verify(req: VerifyRequest, onEvent: (EngineEvent) -> Unit): VerifyResult
    suspend fun repair(req: RepairRequest, onEvent: (EngineEvent) -> Unit): RepairResult
    fun cancel()
}
```

- `EngineEvent`：`SetInfo`、`Progress(phase, permille)`、`FileStarted`、`FileDone`、`Warning`、`Error`、`Detail`。
- 原生错误码映射：`ecNone..ecRecoveryUnsolvable`（17 个）、警告码（9 个）、阶段（8 个）各自映射到 sealed class；文案在 `strings.xml`，原生只提供英文日志行。
- 失败语义：`eSuccess` / `eRepairPossible` / `eRepairNotPossible` / `eCancelled` / `eFileIOError` / `eInvalidCommandLineArguments` / `eLogicError` 等全部显式处理，不允许“默认成功”。

**选项映射**

| UI | libpar2 |
|---|---|
| 冗余度 5/10/20% / 自定义 | `SetRedundancy(percent)` 或 `SetRecoveryBlockCount(n)` |
| 块大小自动 | `SetSourceBlockCount(~2000)`（高级可改块字节数） |
| 卷文件策略 | `SetRecoveryFileScheme(scVariable)`（高级：scUniform/scLimited） |
| 线程数 自动/手动 | `SetThreadCounts(n, fileThreads)` |
| 内存上限 | `SetMemoryLimit(bytes)` |
| 修复后回读 | `Repair(verifyafter)` |
| 原地修复 | `SetInPlaceRepair(true)`（高级，风险提示） |
| 数据跳过/重命名扫描 | v1 关闭；高级设置再暴露 |

### 3.6 前台服务与生命周期（D6）

- `Par2Service`：`startForeground()` + 通知（阶段、百分比、ETA、取消按钮）；`PARTIAL_WAKE_LOCK`（带超时，结束释放）。
- Android 13+：`POST_NOTIFICATIONS` 运行时权限；Android 14+：声明 `FOREGROUND_SERVICE_DATA_SYNC` 与类型；Android 15：`dataSync` 有 6 小时/24 小时配额 → **超大集合可能超时**。
  - M2 决策点：继续 `dataSync`（简单，超时前提示）还是 `specialUse`（需说明 subtype，Play 审核风险）。
- 进程死亡：`session.json` 持久化状态；重开时检测 `RUNNING` 但无活动服务的会话 → 提示“继续/清理”。原生操作不能跨进程复活，继续 = 清理半成品后重跑；创建是幂等的（libpar2 拒绝覆盖已有卷），修复需按备份策略处理。
- 不在 `WorkManager` 里跑长任务（用户主动、可取消、需要即时进度；WorkManager 的 10 分钟限制不适合）。
- 屏幕关闭：默认持有唤醒锁；设置里可关（省电但可能被 Doze 暂停）。
- 通知点击回到运行页；取消从通知/页面都可触发，二次确认。

### 3.7 UI 流程（D7）

```text
Home
 ├─ 创建 → 选文件 → 选项（简单/高级）→ 确认 → Running → Result
 ├─ 校验 → 选 .par2 → 自动加载卷 → 结果（文件表/缺块）→ [修复] → 确认 → Running → Result
 ├─ 修复（从校验结果进入）
 ├─ 历史 → 会话详情 → 日志/再次操作
 └─ 设置 / 关于（许可证、上游版本、源码链接）
```

- 状态机：`Idle → Preparing → Running(phase) → Cancelling → Success/Failed/Cancelled`；所有页面只渲染状态，不各自维护布尔量。
- 空状态/错误态要有“下一步动作”，例如“缺少 3 个恢复块 → 添加 vol 文件 / 重新选择目录”。
- 可访问性：状态不能只靠颜色；进度有文本；触控目标 ≥48dp；支持字体缩放 1.3×；TalkBack 走查。
- 无网络权限；关于页放 GPL 文本、上游 commit、隐私说明（不收集数据）。

---

## 4. 仓库结构

```text
par2cmdline/                         # GitHub fork @ v2.0.0（additive-only）
├── AGENTS.md                        # AI 宪法（≤60 行）
├── README.md                        # 人读：构建/下载/贡献/许可证
├── COPYING / NOTICE                 # 上游 GPL + App 归属说明
├── .agents/
│   ├── MODULES.md                   # 19 个模块的索引
│   ├── maps/                        # 仅覆盖已写代码；首批 5 张
│   ├── decisions/                   # 从 commit 蒸馏的决策快照
│   └── skills/                      # commit-context / map-module / distill-module / fable-mind
├── android/                         # Kotlin + Compose（Gradle 模块 :android）
│   ├── src/main/kotlin/<pkg>/{shell,ops,domain,storage,service,settings,history,native}
│   ├── src/main/res/                # 中英文案、主题、图标
│   ├── src/test/                    # JVM 单测 + Robolectric/Roborazzi
│   └── src/androidTest/             # 仪器测试 + E2E 场景
├── jni/                             # C++ 桥（独立 CMake 工程）
│   ├── CMakeLists.txt
│   ├── bridge/                      # JNI 入口、Observer、句柄/取消
│   ├── facade/                      # 选项/结果/路径校验
│   └── tests/                       # 主机侧 C++ 测试（无第三方框架）
├── scripts/
│   ├── check_knowledge.py           # 地图/模块/决策/体积/行号引用检查
│   ├── check_commits.py             # 非琐碎提交必须有决策块
│   ├── check_upstream_diff.py       # 只允许新增路径
│   └── bootstrap_ci.sh              # 仅 CI 用：SDK/NDK/依赖
├── docs/
│   ├── plan/                        # 本方案
│   ├── design/                      # UX、状态机、错误映射
│   ├── rounds/                      # 每轮 AI 工作记录（轻量）
│   ├── milestones.md                # 跨变更事实：设备矩阵、性能条件
│   └── release/                     # 签名、可复现、发布清单
├── patches/                         # 仅在必须改上游时使用（目标：永远为空）
├── .github/workflows/
│   ├── ci-fast.yml                  # 知识检查 + 上游 ctest + Android 构建/单测
│   ├── ci-device.yml                # 模拟器 E2E + 截图 + 交叉验证
│   ├── release.yml                  # tag → 签名 APK/Release
│   └── nightly.yml                  # 全矩阵 + upstream 同步 + 性能
├── gradle/                          # version catalog、wrapper、依赖校验
├── settings.gradle.kts
├── build.gradle.kts
└── gradle.properties
```

> 上游文件（`src/`、`include/`、`cmake/`、`libs/`、`man/`、`tests/`、根 `CMakeLists.txt`）在树里保持原样；上表省略。

### 4.1 与 appine 结构的对应

| appine | 本项目 | 说明 |
|---|---|---|
| `AGENTS.md` | `AGENTS.md` | 同一角色：编辑前/后/事实三段式 |
| `.agents/MODULES.md` | 20 个模块 | 不照抄 72 个；从实际代码边界出发 |
| `.agents/maps/*.md` | 首批 5 张 P0 地图 | 只写已实现代码，不写设计提案 |
| `.agents/decisions/*.md` | 同左 | commit 里的决策块蒸馏而来 |
| `.agents/skills/` 四技能 | 同左（CI-only 改造） | commit-context / map-module / distill-module / fable-mind |
| `core/`（自己的引擎） | 上游 `src/` + `include/` + `jni/` | 引擎就是 par2cmdline；`jni/` 是桥 |
| `android/`（Kotlin App） | `android/` | 同一角色 |

> **为什么没有 `core/` 目录**：appine 的 `core/` 是它自研的引擎；我们的引擎是上游 par2cmdline。把上游整体保留在仓库根，才能让 GitHub 识别 fork、让 `git merge upstream/main` 继续可用；`jni/` 承担 appine 里 `core/` 与 `android/` 之间的桥接层。知识层（`.agents/`）仍然与产品代码完全解耦。

---

## 5. 里程碑（以 CI 绿色为准）

> “轮次”指一次 AI 工作会话（含若干次 CI 迭代），不是自然日。每个里程碑结束都要更新 `docs/milestones.md` 和受影响的地图。

### M0 · 骨架与流水线（1–2 轮）

**目标**：证明“零本地依赖 + Actions 能构建 Android + libpar2”这条链路成立。

- Fork 上游；启用 Actions；保护 `main`；确认本机 `gh` 已登录（当前为 `llllllllqq`）。
- 提交：`AGENTS.md`、`.agents/MODULES.md`、三份 plan 文档、`scripts/check_*.py`。
- `ci-fast.yml`：`knowledge` + `native-host`（上游 ctest）+ `android`（lint/unit/assemble）。
- `runner-probe.yml`：打印 runner 的 CMake/JDK/SDK/NDK/`/dev/kvm`，启动一次空模拟器并截图。
- Gradle + “Hello Compose” + JNI `version()`（返回上游版本字符串）→ 产出 APK artifact。
- 验证 `jni/CMakeLists.txt` 的 `add_subdirectory(父目录)` 方案；确认 16KB 对齐。

**验收**：`runner-probe` 成功；`ci-fast` 的 `knowledge`/`native-host`/`android` 三个 job 全绿；APK 可下载；无本地安装。

### M1 · 纵切：创建→校验→破坏→修复（2–3 轮）

**目标**：用固定夹具在 App 私有目录跑通完整闭环，先不接 SAF/前台服务。

- JNI：`create/verify/repair/cancel`，Observer 回调，错误码映射。
- 最小 Compose：Home + Create + Running + Result；进度/取消可用。
- 夹具：64MB 随机文件（CI 生成），10% 冗余；翻坏 1 字节。
- 仪器测试：完整闭环；测试后把产物 `adb pull` 出来，用主机 `par2` 交叉校验。
- 首批地图：`jni/bridge`、`android/domain`。

**验收**：A3/A4；截图 artifact；测试报告 artifact；`par2 verify` 日志。

### M2 · 真文件、服务与恢复（2–4 轮）

**目标**：从“测试夹具”变成“用户能选真实文件并用”。

- 所有文件访问引导/检测；API 26–29 旧权限；API 30+ `MANAGE_EXTERNAL_STORAGE`。
- 前台服务 + 通知 + 取消 + 唤醒锁；Android 13/14/15 权限与类型。
- 会话工作区、`session.json`、历史列表、日志导出。
- 进程死亡恢复；创建取消清理；修复备份策略。
- 地图：`android/storage`、`android/service`、`upstream/build`。

**验收**：A5/A6；模拟器上 `appops set ... MANAGE_EXTERNAL_STORAGE allow` 后读写 `/sdcard`；杀进程恢复场景。

### M3 · 正确性、体验与性能（2–3 轮）

**目标**：达到可分发的质量。

- 全量错误/警告文案；文件名 Unicode/超长/危险路径；缺卷提示；不可修复解释。
- 大文件（1GB/4GB 稀疏）、低内存、线程/内存设置；性能基准 JSON。
- 历史/设置/关于；中英双语；深色/浅色；字体缩放；TalkBack 基本走查。
- 截图矩阵（Roborazzi + 模拟器）；视觉回归基线。
- 地图刷新；决策蒸馏。

**验收**：A7；夜间 1GB 基准不回归；截图对比通过。

### M4 · 发布（1–2 轮）

**目标**：可安装、可复现、可合规分发。

- 签名（Secrets + environment）；`release.yml`：APK/AAB、`apksigner verify`、`zipalign -c -P 16`、SHA256、GitHub Release。
- 源码与 GPL 说明；可复现构建说明；GitHub Release 说明。
- README、隐私说明（无网络/无收集）、变更日志。
- 最终真机走查（由你完成；CI 只能覆盖模拟器）。

**验收**：tag 触发的 Release 可下载安装；APK 签名/16KB 对齐校验通过；源码包完整。

### M5（可选）

- SAF 工作区模式（Play 合规）、多任务队列、PAR1、分享入口、benchmark 对比、上游新版本升级。

---

## 6. 测试与验证策略（摘要，细节见 02）

| 层级 | 内容 | 运行位置 | 作用 |
|---|---|---|---|
| L0 | 上游 `ctest` 78 项 | Actions `native-host` | 证明 fork 的上游部分未被破坏 |
| L1 | `jni/facade` C++ 测试 + 选项/错误映射 | Actions | 桥接逻辑不依赖 Android |
| L2 | JVM 单测 + Robolectric/Roborazzi | Actions | 状态机、格式化、截图基线，无需模拟器 |
| L3 | 仪器测试 + E2E 场景 | Actions 模拟器（API 34/36） | JNI、服务、存储、UI 集成 |
| L4 | 与上游 CLI 双向交叉校验 | Actions | 产物兼容性，最强正确性证据 |
| L5 | 真机矩阵（API 26/30/34/36，CJK，大文件） | 你的设备 | 模拟器覆盖不到的行为 |

**交叉校验的具体做法**：

1. App 创建 → `adb pull` 源文件与 `.par2` → 主机 `par2 verify` 必须绿。
2. 主机 `par2 create` → 推到模拟器 → App 校验/修复 → 拉回 → 主机 `par2 verify` 必须绿。
3. 翻坏字节 → App 修复 → 拉回 → `sha256sum` 与原始一致。

**测试数据**：小夹具（1MB/64MB）进 CI 生成，不入库大文件；CJK/emoji 文件名单独场景；4GB 用 `truncate` 稀疏文件，夜间跑。

---

## 7. 风险登记

| 风险 | 概率/影响 | 缓解 | 验证 |
|---|---|---|---|
| CI-only 反馈慢、排队 | 高/中 | fast lane ≤10min；并发取消；缓存；设备 lane 按 label 触发 | run 时长统计 |
| 模拟器 flaky/启动失败 | 高/中 | `android-emulator-runner` + 重试 1 次；失败上传 logcat/截图；夜间全矩阵 | 连续 10 次成功率 |
| Fork 的 Actions 默认关闭/权限不足 | 中/低 | M0 用 `gh` 检查并启用；分支保护单独配置 | probe run |
| v2.0.0 新、API 变动 | 中/中 | pin tag；只依赖公开头；升级独立 PR + 全验收 | 升级演练 |
| GPL 合规 | 高/高 | 全仓 GPL；Release 附源码；NOTICE；不闭源分发 | 发布清单 |
| 所有文件访问被 Play/F-Droid 审核限制 | 高/中 | v1 只走 GitHub Releases；SAF 作为 M5 | 分发策略 |
| Android 15 FGS 6h 限制 | 中/高 | 任务前预估时长并警告；M2 评估 `specialUse`；支持断点重跑 | API 36 测试 |
| 大文件内存/OOM | 中/高 | `SetMemoryLimit`；默认保守；OOM 错误给建议；分块参数校验 | 低内存模拟器/1GB |
| 文件名编码/路径穿越 | 中/高 | UTF-8→UTF-16/byte[]；libpar2 已 defuse；App 再校验 | CJK/emoji/`..` 用例 |
| 取消后半成品 | 中/高 | `Cancel` + 清理逻辑；in-place 明确提示；测试断言 | A5 |
| 供应链/密钥 | 中/高 | Actions 按 SHA pin；最小权限；release 环境保护；密钥只进 Secrets | 审计 |
| 可复现构建不达标 | 中/中 | 固定 AGP/Gradle/NDK/CMake；依赖锁定；`SOURCE_DATE_EPOCH` | 两次构建比对 |
| AI 过度自信/假验证 | 中/高 | “无 run URL 不算通过”；verifier 子代理；地图 Evidence 字段 | 评审抽查 |

---

## 8. 人与 AI 的分工

**AI 负责（默认全部）**

- 所有 Kotlin/C++/Gradle/CMake/CI/脚本/文档/测试代码。
- 分支、提交、PR、读 CI 日志、修失败、下载并检查截图/APK。
- 地图/决策维护、里程碑记录、发布说明草稿。

**必须由你做（人或账号持有者）**

- 确认许可证与分发策略；创建/授权 GitHub fork；启用 Actions、分支保护。
- 持有签名密钥、GitHub Secrets；在真机上做最终验收。
- 产品取舍（v1 存储模式、是否上 Play、命名/图标/文案基调）。
- 对“不可逆/对外”的动作拍板（发版、改许可证）。

> “全程 AI 开发”= 人不写代码；不等于人不出决策、不持有密钥、不做真机验收。

---

## 9. 已确认的决定（2026-12-05）

1. **仓库**：`llllllllqq/hellopar`，public fork；默认分支 `main`，基于上游 `v2.0.0`。
2. **分发与存储**：v1 只走 **GitHub Releases**；所有文件访问；暂不做 Google Play、暂不做 F-Droid。
3. **许可证**：全仓 **GPL-2.0-or-later**。
4. **命名**：App 名 `HelloPar`；包名 `io.github.llllllllqq.hellopar`。
5. **构建**：零本地依赖；所有构建/测试/发布走 GitHub Actions。

> F-Droid 未取消，只是暂缓：`release/dist` 模块与 `metadata/` 布局保留在计划里，等产品稳定后再接；v1 验收不依赖它。

## 10. 参考

- [par2cmdline v2.0.0 Release](https://github.com/Parchive/par2cmdline/releases/tag/v2.0.0)
- [par2cmdline README（CMake、库用法）](https://github.com/Parchive/par2cmdline/blob/v2.0.0/README.md)
- [libpar2.h（公开 API/observer/cancel）](https://github.com/Parchive/par2cmdline/blob/v2.0.0/include/par2/libpar2.h)
- [Appine 仓库](https://github.com/mthli/appine)（`AGENTS.md`、`.agents/`）
- [Android 存储访问](https://developer.android.com/training/data-storage)、[前台服务类型](https://developer.android.com/develop/background-work/services/fgs/service-types)
