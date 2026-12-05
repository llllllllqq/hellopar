# 知识与模块 · 把 appine 的记忆闭环搬过来

> 配套：[01-总体方案](01-overall-plan.md) · [02-CI 流水线](02-ci-pipeline.md)
> **2026-12-05 slim-fork 更新**：上游 `tests/`、`man/` 和全部
> `build-check-*` 工作流已删除，`native-host` 不再存在；模块表与技能描述
> 中的对应项属于最初设计。当前模块注册表以 `.agents/MODULES.md` 为准，
> 必检项为 `knowledge` 与 `android`（设备改动加 `device`）。

> 目标：让每次 AI 会话**先读该读的、只读写必要的、把结论沉淀回仓库**；并且用 CI 把“别写太长/别写行号/别忘了决策”变成机械检查。

---

## 1. 三层记忆 + 两类证据

| 层 | 位置 | 回答什么 | 谁写 | 何时写 |
|---|---|---|---|---|
| 模块注册表 | `.agents/MODULES.md` | “这个仓库有哪些模块、在哪” | 人/AI 初始化 | 模块增删时 |
| 模块地图 | `.agents/maps/<id>.md` | “**现在**怎么运作” | AI（研究+验证） | 行为变化后 |
| 决策快照 | `.agents/decisions/<id>.md` | “**为什么**这么设计” | AI 从 commit 蒸馏 | 定期/非琐碎提交 |
| 历史 | `docs/rounds/NNN-*.md` | “这一轮做了什么、留下什么” | AI | 每轮结束 |
| 跨变更事实 | `docs/milestones.md` | 设备矩阵、性能条件、已知 flaky | AI | 里程碑/发现时 |
| 证据 | CI run URL / artifact / commit SHA | “谁证明它真的能跑” | CI | 每次验证 |

**核心纪律**：事实、决策、历史、证据**分库存放**，不混写。地图里不写“我们打算”，只写“现在如此”；决策里不写“当前代码长什么样”，只写取舍。

---

## 2. `AGENTS.md` 草案（≤60 行）

> 仓库根目录用英文写，便于开源协作；与用户交流仍用中文。

```markdown
# AGENTS.md

This repository is a GitHub fork of Parchive/par2cmdline with an Android GUI.
`src/`, `include/`, `cmake/`, `libs/`, `man/`, `tests/` and the root
`CMakeLists.txt` are upstream. They are read-only for us.

## Before editing

1. Read `.agents/MODULES.md`; identify the module ids you will touch.
2. Read only those modules' `maps/` and `decisions/`. Do not load unrelated
   modules.
3. Expand into source only to answer a named question. Stop as soon as
   behavior, boundaries, invariants and the verification path are clear.
4. Run `git log --oneline -10 -- <paths>` for files you will change.
5. Prefer an existing decision over inventing a new one. If you must change a
   decision, add `SUPERSEDES:` and explain why.

## While editing

- Smallest correct change. No drive-by refactors, renames or reformatting.
- Never edit upstream paths. If an upstream patch is unavoidable, put it in
  `patches/`, add a decision block, and prefer sending it upstream.
- C++: no exception may cross a JNI boundary; every entry point catches and
  returns a result code.
- Kotlin: UI state is immutable; engine calls run on `Dispatchers.IO`; no
  business logic inside Composables.
- No network permission, analytics or telemetry.

## After editing

- Do not build locally. Push the branch and let GitHub Actions verify.
- Required checks: `knowledge`, `android`; device changes also
  need `device`.
- A claim without a CI run URL is not evidence. Read `--log-failed` first.
- Non-trivial changes need one structured commit with:
  `MODULE:`, `WHY:`, `ALTERNATIVES:`, `CHOSEN:`, `TRADEOFFS:`, `RISKS:`,
  `TESTS:` (and `SUPERSEDES:` when replacing a decision).
- If behavior changed, refresh the affected map. If you cannot, report
  `map stale: <module-id>` instead of silently leaving it wrong.
- Put unresolved bugs in the map's `Confirmed bugs / technical debt`;
  remove them when fixed.

## Facts

- Maps describe how it works today; they contain no `path:line` references.
- Low-confidence claims go to `Open questions`, not into prose.
- When unsure, say "unverified" and propose the cheapest CI check.
```

**机械检查**（`scripts/check_knowledge.py`）：

- ≤60 行、≤4KB；
- 必须含 `Before editing` / `After editing` / `Facts` 三段；
- 不得把 `src/` 写成可编辑路径（检查 “upstream ... read-only” 存在）。

---

## 3. `.agents/MODULES.md`：20 个模块

命名规则：小写字母/数字/连字符，`/` 表示子模块；模块 ID 与路径有稳定映射。

| ID | 一句话职责 | 路径 | 地图优先级 |
|---|---|---|---|
| `upstream/libpar2` | 我们依赖的上游公开 API 契约（Creator/Verifier/Observer/Cancel） | `include/par2/` | P1 |
| `upstream/build` | 上游 CMake/测试如何被我们构建与验证 | `CMakeLists.txt`、`cmake/`、`tests/` | P0 |
| `jni/build` | JNI 的 CMake 工程、NDK/ABI/16KB/STL 设置 | `jni/CMakeLists.txt` | P1 |
| `jni/bridge` | JNI 入口、句柄、取消、Observer 回调、线程 attach | `jni/bridge/` | **P0** |
| `jni/facade` | 选项/结果/错误码/路径校验的 C++ 封装 | `jni/facade/` | P1 |
| `android/shell` | Application、DI、导航、主题、启动 | `android/src/main/kotlin/<pkg>/shell/` | P2 |
| `android/ops` | 创建/校验/修复的页面与 ViewModel | `.../ops/` | P1 |
| `android/domain` | 引擎接口、状态机、结果模型、错误映射 | `.../domain/` | **P0** |
| `android/native` | Kotlin 侧 JNI 声明、回调编组、库加载 | `.../native/` | P1 |
| `android/storage` | 所有文件访问、会话工作区、历史、SAF 预留 | `.../storage/` | **P0** |
| `android/service` | 前台服务、通知、唤醒锁、进程死亡恢复 | `.../service/` | **P0** |
| `android/settings` | DataStore 偏好、线程/内存/语言/主题 | `.../settings/` | P2 |
| `android/history` | 会话列表、结果、日志导出 | `.../history/` | P2 |
| `test/host` | C++ facade 测试、JVM 单测、Robolectric/Roborazzi | `jni/tests/`、`android/src/test/` | P1 |
| `test/device` | 仪器测试、E2E 场景、截图脚本 | `android/src/androidTest/` | P1 |
| `build/gradle` | Gradle/AGP/版本目录/wrapper/依赖校验 | `build.gradle.kts`、`gradle/`、`settings.gradle.kts` | P2 |
| `build/ci` | 工作流、脚本、缓存、产物 | `.github/workflows/`、`scripts/` | P1 |
| `docs/ai` | AGENTS、MODULES、maps/decisions、知识检查脚本 | `.agents/`、`AGENTS.md`、`scripts/check_*.py` | P1 |
| `docs/product` | UX 流程、文案、i18n、隐私说明 | `docs/design/`、`android/src/main/res/` | P2 |
| `release/dist` | 签名、可复现、GitHub Release 清单 | `docs/release/` | P2 |

> `<pkg>` = `io.github.llllllllqq.hellopar`（默认）。地图只给**已存在**的模块写；M1 结束先写 2 张，M2 结束到 5 张。

**地图优先级含义**：P0 = 最复杂/最易被 AI 改错，先写且保持最新；P1 = 有明确契约，按需写；P2 = 结构简单，地图可后补。

---

## 4. 模块地图模板

```markdown
# jni/bridge

Verified: 2026-12-12
Evidence: ci-device run https://github.com/<owner>/<repo>/actions/runs/<id>
Covers: jni/bridge/**, android/src/main/kotlin/<pkg>/native/**

## Responsibility

一句话：JNI 边界如何把 libpar2 的调用/回调/取消暴露给 Kotlin。

## Entry points and key types

- 对外：`Par2Native.create/verify/repair/cancel`
- 关键类型：`NativeHandle`、`ObserverBridge`、`ResultCode`

## Data flow

Kotlin(Dispatchers.IO) → nativeRun → Par2Creator/Verifier → ObserverBridge
→ JNI callback → StateFlow → UI。取消：主线程 → nativeCancel → handle->Cancel。

## Dependencies

- 上游 `par2::Par2Creator`、`par2::Par2Verifier`、`par2::Par2Observer`
- `jni/facade` 的选项/结果映射
- 无 Android API 依赖（保证 host 可测）

## Invariants and gotchas

- 同一进程同时只有一个活动操作；句柄在操作结束前不得释放。
- Observer 回调来自工作线程；必须 attach，且不能抛异常穿透 JNI。
- 文件名用 UTF-8 byte[] 过边界，不用 NewStringUTF。
- Cancel 后必须 ClearCancel 才能复用句柄。

## Confirmed bugs / technical debt

- （空；有则写现象/影响/临时规避，不写行号）

## Open questions

- 多任务队列是否需要 handle-based API？（v2 再定）
```

**规则**

1. **只写现状**：不写“计划”“重构方案”“变更日志”；那些进 `docs/plan/` 或 commit。
2. **不写行号/路径引用**：`foo.cpp:123` 一律禁止；证据留在研究子代理的报告里，地图只留结论。
3. **单文件预算**：≤30KB 且 ≤500 行（约 13k tokens）；超了就拆模块（例如 `jni/bridge-callbacks`）。
4. **必填元数据**：`Verified: YYYY-MM-DD`、`Evidence:`（CI run 或 commit）、`Covers:`（glob）。
5. **低置信不写死**：进 `Open questions`；验证后再升级为正文。
6. **每条断言可核验**：能被代码/CI/文档证实；不能证实的删掉。

---

## 5. 决策：写进 commit，再蒸馏成快照

### 5.1 提交信息格式

```text
feat(jni): run libpar2 in-process with an observer bridge

MODULE: jni/bridge
WHY: A GUI needs phase progress, per-file results and reliable cancel;
the CLI's stdout does not provide them in a stable form.
ALTERNATIVES: exec the par2 binary from nativeLibraryDir and parse stdout.
CHOSEN: link libpar2 v2.0.0 and implement par2::Par2Observer in JNI.
TRADEOFFS: C++ bridge must attach threads and marshal strings; ~600 LOC.
RISKS: v2.0.0 is new; API may change. Pinned tag + wrapper isolates it.
TESTS: ci-fast run <url>; ci-device run <url> (E2E create/verify/repair)
SUPERSEDES: D2 (if replacing an earlier choice)
```

- 琐碎改动（纯 typo/注释/格式，≤5 行且无逻辑）可省略，提交标题加 `[trivial]`。
- 非琐碎：每个受影响模块一条 `MODULE:` 块；多个模块就多块。
- 不写隐藏指令/推理过程/密钥；不 amend 别人的提交；不 force-push 共享分支。

### 5.2 蒸馏快照

```markdown
# jni/bridge — decisions

## D4 · JNI 进程内集成
Status: active
Supersedes: D2
Why: ...
Alternatives: ...
Chosen: ...
Tradeoffs: ...
Risks: ...
Evidence: commit <sha>, ci run <url>
```

- 真相源是 git 历史：`git log --all --grep="MODULE: jni/bridge"`。
- ID 稳定，`D1..Dn` 永不重编号；替换用 `SUPERSEDES`，不改写历史。
- 活动决策 >30 条时，拆成 `Constraint index`（一行一条）+ `Active`（近期/细微），压缩掉的全文用 `git show <sha>:<path>` 指回。

---

## 6. 四个技能（按 CI-only 改造）

| 技能 | 何时用 | 输入 | 输出 | CI-only 改造 |
|---|---|---|---|---|
| `commit-context` | 非琐碎提交前 | staged diff、会话意图 | 结构化 commit message | 本地不跑构建；`TESTS:` 必须贴 CI run URL 或写“待 CI” |
| `map-module` | 行为变化后 / 新模块 | 模块 ID、关注点清单 | 地图（无行号） | 证据用 CI run/commit；运行时断言必须由 CI 观察过 |
| `distill-module` | 决策 >10 条 / 里程碑 | git log 的 `MODULE:` 块 | `decisions/<id>.md` | 只读 git，不需要构建 |
| `fable-mind` | 每个任务开始/结束 | 任务卡 | 自检与最终门禁 | 第一条改为“CI 日志/截图是现场” |

### 6.1 `fable-mind` 七律（本项目版）

1. **CI 是现场**：不要凭记忆说“应该能跑”；看 run URL、日志、截图。
2. **请求就是规格**：数清交付物（几个页面/几条命令/几种错误），别漏。
3. **先根因再修**：失败日志的第一处错误，比后面 50 行连锁报错更重要。
4. **最小正确改动**：一次只改一个变量；不顺手重构。
5. **检查必须可能失败**：一个永远绿的测试等于没测；故意破坏一次，确认它会红。
6. **报告实际发生的**：不说“已修复”，说“run X 的 job Y 从红变绿，证据是 …”。
7. **困惑是信号**：同一方法失败两次就停，换假设或问人。

**失败模式图鉴**：太容易相信（CI 没跑就说通过）、修错东西（改测试而不是改 bug）、证明太少（只跑单测不跑 E2E）、偏离请求（加了没要求的功能）、精力错配（在 1% 的边界上花 80% 时间）。

### 6.2 `map-module` 的对抗式流程

1. 按**关注点**拆，不按文件拆：小模块 3 个、中模块 4 个、大模块 5–6 个。
2. 研究子代理读代码/CI，产出带 `path:line` 的**报告**（不进地图）。
3. **另一个独立子代理**验证报告中的可核验断言，逐条给 `confirmed/refuted/partial/unverifiable`；小模块 8–10 条、中 12–15、大 ≥15。
4. 低置信/无证据 → `Open questions`，即使验证者说“应该对”。
5. 写地图：只写结论、无引用、控制体积；填 `Verified/Evidence/Covers`。
6. 合并前跑 `check_knowledge.py`。

> 验证者不得验证自己研究的内容；研究者和验证者不共享结论，只共享“待验证断言”。

---

## 7. 每轮 AI 工作循环（与 02 的 CI 循环配套）

```text
1. 同步 main；读 AGENTS.md → MODULES.md
2. 选模块；只读对应 maps/decisions（最多 3 个模块）
3. 写任务卡：交付物数量 / “完成”的可观测定义 / 第一个 CI 检查
4. 建分支；最小改动；自审 diff（请求 vs 实际）
5. 纯文本检查（可选）：python3 scripts/check_knowledge.py
6. 结构化提交；push；gh pr checks --watch
7. 红：--log-failed → 根因 → 修；同假设 2 次失败就停
8. 绿：下载截图/APK/报告审查；把 run URL 写进 PR/提交
9. 合并；刷新地图；docs/rounds 记 5–10 行；更新 milestones（如需要）
```

**任务卡模板**（写在 PR 描述或 `docs/rounds`，≤10 行）：

```text
交付物：3 个（Create 页、Running 页、E2E 用例）
完成：模拟器上 64MB→创建→校验→破坏→修复→校验全绿；截图可见进度
第一检查：ci-device 的 E2E job
不做：SAF、后台队列
```

---

## 8. 子代理分工（DSH 里怎么用）

| 角色 | 职责 | 不做什么 | DSH 方式 |
|---|---|---|---|
| `implementer` | 在指定模块内改代码 | 不改其他模块、不写地图 | 主会话直接做，或 `subagent` |
| `researcher` | 读代码/CI，产出带证据的报告 | 不写最终地图 | `subagent`（独立上下文） |
| `verifier` | 独立核验断言 | 不复用研究者的结论 | `subagent`（新上下文） |
| `reviewer` | 对照请求审 diff/测试/声明 | 不重写代码 | `subagent_fork`（继承会话） |
| `ci-doctor` | 读失败日志，给根因与最便宜验证 | 不猜、不灌全量日志 | `subagent` 或主会话 |
| 多模块地图 | 按关注点 fan-out + 汇总 | 不让同一代理研究+验证 | `workflow` |

**评审门禁**（说“完成”前）：

- 重读用户请求，数交付物；
- 通读 diff，找无关改动；
- 核对每条声明是否有 run URL；
- 确认检查真的针对改动跑过（不是“上次也绿”）；
- 看截图/报告，不靠想象。

---

## 9. Token 预算（硬约束）

| 文件 | 上限 | 约 token | 超了怎么办 |
|---|---|---|---|
| `AGENTS.md` | 4KB / 60 行 | ~1.7k | 删例子，留规则 |
| `.agents/MODULES.md` | 12KB | ~5k | 合并 P2 模块 |
| 单张地图 | 30KB / 500 行 | ~13k | 拆模块，不压缩关键不变量 |
| 单模块 decisions | 20KB | ~8k | 压缩成 Constraint index |
| PR 描述 | 6KB | ~2.5k | 链到 run/issue |
| `docs/rounds` 单篇 | 4KB | ~1.7k | 只留结论与遗留 |

**读法**：先地图/决策摘要 → 只为具名问题展开源码 → 答案够了就停。**禁止**一次性加载所有地图、通读上游 `src/`、把 20k 行 CI 日志灌进上下文。

---

## 10. CI 知识门禁（`check_knowledge.py` / `check_commits.py`）

### 10.1 `check_knowledge.py`

- `MODULES.md`：ID 唯一、匹配 `[a-z0-9-]+(/[a-z0-9-]+)*`、路径存在、每行 4 列。
- `maps/*.md`：文件名 = 模块 ID 的 `/`→`__`；必含七个标题；`Verified:` 可解析；`Evidence:` 非空；`Covers:` 的 glob 至少命中一个文件；≤30KB/500 行；**不含** `\b[\w./-]+\.(c|cc|cpp|h|hpp|kt|kts|md):\d+`。
- `decisions/*.md`：`D\d+` 唯一；`Supersedes` 指向存在 ID；每块六字段齐全。
- `AGENTS.md`：≤60 行；含三段。
- 文档相对链接存在。
- 只用 Python 标准库；CI 与本地（可选）行为一致。

### 10.2 `check_commits.py`

- 对 `BASE..HEAD` 的每个提交：
  - 若 `git diff --numstat` 总增删 >5 行且不是纯文档/纯格式：必须有 `MODULE:` 与 `WHY/ALTERNATIVES/CHOSEN/TRADEOFFS/RISKS/TESTS`；
  - `[trivial]` 标题可豁免；
  - 禁止 `BEGIN PRIVATE KEY`、`password=`、`token=` 等模式；
  - `TESTS:` 允许写“pending CI”，但合并前 PR 检查会要求更新（v1 先警告）。

### 10.3 `check_upstream_diff.py`

- 对比 `upstream/main...HEAD`，只允许 §3.3 列出的新增/修改路径；出现 `src/**` 等改动直接失败。
- 同时检查 `patches/` 是否为空；非空必须在 PR 描述里说明原因。

---

## 11. 启动顺序（避免“设计提案伪装成地图”）

| 阶段 | 写什么 | 不写什么 |
|---|---|---|
| M0 | `AGENTS.md`、`MODULES.md`、本三份 plan | 任何地图（还没有可描述的现状） |
| M1 | 地图：`jni/bridge`、`android/domain` | 未实现模块的地图 |
| M2 | 地图：`android/storage`、`android/service`、`upstream/build` | 凭设计想象写“将来如何” |
| M3 | 按痛点补 P1/P2；蒸馏 decisions | 把地图写成变更日志 |
| M4 | `release/dist` 的发布清单（不是地图） | — |

> 地图的价值在于“可信”；宁可少一张，也不要写一张没验证过的。

---

## 12. 一页速查

- 改代码前：`MODULES.md` → 相关 `maps/` + `decisions/` → `git log -10`。
- 改代码后：push → CI → 看 `--log-failed` → 绿了再说话。
- 提交：`MODULE/WHY/ALT/CHOSEN/TRADEOFFS/RISKS/TESTS`。
- 地图：现状、无行号、≤30KB、有 `Verified/Evidence/Covers`。
- 决策：git 是真相源；`D` 编号稳定；`SUPERSEDES` 不改历史。
- 不确定：写 `Open questions`，别说“应该可以”。
