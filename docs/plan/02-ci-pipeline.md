# CI 流水线 · 零本地依赖的构建、验证与发布

> 配套：[01-总体方案](01-overall-plan.md) · [03-知识与模块](03-knowledge-system.md)
> **2026-12-05 slim-fork 更新**：当前只有 `ci-fast.yml` 和 `ci-device.yml`。
> 上游 `build-check-*`、`build-push`、`build-release` 以及 `native-host` job 均已删除。
> 下文保留最初的流水线设计（含 native-host），作为历史方案；命令与检查项以
> 仓库中的两个 workflow 为准。

> 原则：**仓库里只有源码和配置；所有产物由 GitHub Actions 生成；AI 以 run URL / 日志 / artifact 为唯一事实来源。**

---

## 1. 设计原则

1. **Source-only**：不提交 `.so`、APK、`local.properties`、SDK/NDK、Gradle 缓存；上游 `libpar2` 在 CI 里从源码编。
2. **Fast lane 优先**：每次 push 10 分钟内给出“能不能编、单测过不过、知识检查过不过”；重型模拟器测试按需/夜间跑。
3. **产物即眼睛**：截图、JUnit 报告、logcat、APK、benchmark JSON 都上传 artifact；AI 下载后审查，替代本地运行。
4. **最小权限**：默认 `contents: read`；只有 release job 有 `contents: write`，且走受保护的 `release` environment。
5. **可复现**：固定 JDK/AGP/Gradle/Kotlin/NDK/CMake 版本；Gradle 依赖校验；Actions 按 commit SHA pin。
6. **失败可诊断**：每个 job 有 `timeout-minutes`；失败时上传 logcat/截图/报告；job summary 写关键版本与耗时。

---

## 2. 工作流地图

| 工作流 | 触发 | 内容 | 目标时长 | 是否阻塞合并 |
|---|---|---|---|---|
| `ci-fast.yml` | push / PR | knowledge、上游 ctest、Android lint+unit+assemble | ≤10 min | 是 |
| `ci-device.yml` | PR 加 `device` label、push main、手动 | 模拟器 API 34/36 E2E、截图、交叉校验 | ≤25 min | main 必须；PR 按 label |
| `release.yml` | tag `v*` | 签名 APK/AAB、校验、GitHub Release | ≤20 min | 发版门禁 |
| `nightly.yml` | 每天 02:00（Asia/Shanghai） | API 26/30/34/36 全矩阵、upstream 同步、1GB 基准 | ≤60 min | 否，失败开 issue |
| `runner-probe.yml` | 手动 | 版本/KVM/模拟器启动探测 | ≤10 min | M0 一次性 |

> 上游自带的 `.github/workflows/build-check-*.yml` 保留，作为“上游未被破坏”的额外信号；可在 fork 设置里禁用 Windows/macOS/FreeBSD 以省时间，只留 Linux。

---

## 3. `ci-fast.yml`（骨架）

```yaml
name: ci-fast
on:
  push:
    branches: [main, 'ai/**']
  pull_request:
    branches: [main]
  workflow_dispatch:

permissions:
  contents: read

concurrency:
  group: ci-fast-${{ github.ref }}
  cancel-in-progress: true

jobs:
  knowledge:
    runs-on: ubuntu-24.04
    timeout-minutes: 5
    steps:
      - uses: actions/checkout@v4
        with: { fetch-depth: 0 }
      - name: Knowledge lint
        run: python3 scripts/check_knowledge.py
      - name: Commit lint
        env:
          BASE_SHA: ${{ github.event.pull_request.base.sha || github.event.before }}
        run: python3 scripts/check_commits.py "$BASE_SHA" HEAD
      - name: Upstream diff guard
        run: python3 scripts/check_upstream_diff.py

  native-host:
    runs-on: ubuntu-24.04
    timeout-minutes: 15
    steps:
      - uses: actions/checkout@v4
      - name: Configure
        run: cmake -S . -B build-host -DCMAKE_BUILD_TYPE=Release -DPAR2_BUILD_TESTS=ON
      - name: Build
        run: cmake --build build-host -j"$(nproc)"
      - name: Test
        run: ctest --test-dir build-host --output-on-failure
      - uses: actions/upload-artifact@v4
        with:
          name: par2-host
          path: build-host/par2
          if-no-files-found: error
      - uses: actions/upload-artifact@v4
        if: always()
        with:
          name: native-host-logs
          path: build-host/Testing/**
          if-no-files-found: ignore

  android:
    runs-on: ubuntu-24.04
    timeout-minutes: 25
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
      - uses: android-actions/setup-android@v3
        with:
          packages: >-
            platforms;android-36
            build-tools;36.0.0
            ndk;28.2.13676358
            cmake;3.22.1
      - uses: gradle/actions/setup-gradle@v4
        with:
          cache-read-only: ${{ github.event_name == 'pull_request' }}
      - name: Lint, unit tests, assemble
        run: >-
          ./gradlew --no-daemon --stacktrace
          :android:lintDebug
          :android:testDebugUnitTest
          :android:assembleDebug
      - name: Verify packaged native libs
        run: |
          APK=$(ls android/build/outputs/apk/debug/*.apk | head -1)
          unzip -l "$APK" | grep -E 'lib/(arm64-v8a|x86_64)/libpar2jni\.so'
          "$ANDROID_HOME"/build-tools/36.0.0/zipalign -c -P 16 -v 4 "$APK"
      - uses: actions/upload-artifact@v4
        if: always()
        with:
          name: android-debug
          path: |
            android/build/outputs/apk/debug/*.apk
            android/build/reports/**
            android/build/test-results/**
          if-no-files-found: ignore
```

**要点**

- `native-host` 直接构建仓库根的上游 CMake；这证明 fork 的 `src/include/tests` 没被动过。
- `android` job 通过 Gradle 的 `externalNativeBuild` 编 `jni/`，间接编 `libpar2`；`unzip -l` + `zipalign -c -P 16` 检查 ABI 与 16KB 页对齐。
- `knowledge` 不依赖任何 pip 包；`check_knowledge.py` 只用标准库。
- 缓存策略：Gradle 用 `setup-gradle`；`build-host` 可加 `actions/cache`（key 取上游文件哈希），但上游测试只需 ~30s，先不缓存，减少失效排查。

---

## 4. `ci-device.yml`（骨架）

```yaml
name: ci-device
on:
  pull_request:
    types: [opened, synchronize, reopened, labeled]
  push:
    branches: [main]
  workflow_dispatch:

permissions:
  contents: read

concurrency:
  group: ci-device-${{ github.ref }}
  cancel-in-progress: true

jobs:
  device:
    if: >-
      github.event_name != 'pull_request' ||
      contains(github.event.pull_request.labels.*.name, 'device')
    runs-on: ubuntu-24.04
    timeout-minutes: 40
    strategy:
      fail-fast: false
      matrix:
        api: [34, 36]        # API 36 镜像先在 runner-probe 确认；没有就只跑 34
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '17' }
      - uses: android-actions/setup-android@v3
        with:
          packages: >-
            platforms;android-36
            build-tools;36.0.0
            ndk;28.2.13676358
            cmake;3.22.1
            system-images;android-${{ matrix.api }};google_apis;x86_64
      - uses: gradle/actions/setup-gradle@v4
      - name: Instrumented E2E + screenshots
        uses: reactivecircus/android-emulator-runner@v2
        with:
          api-level: ${{ matrix.api }}
          target: google_apis
          arch: x86_64
          profile: pixel_6
          disable-animations: true
          emulator-options: >-
            -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim
            -camera-back none -camera-front none
          script: |
            set -e
            ./gradlew --no-daemon :android:connectedDebugAndroidTest
            adb shell am start -W -n io.github.llllllllqq.hellopar/.MainActivity
            sleep 3
            adb exec-out screencap -p > "screenshot-api${{ matrix.api }}.png"
            mkdir -p artifacts
            adb pull /sdcard/Android/data/io.github.llllllllqq.hellopar/files/e2e \
              artifacts/e2e || true
            adb logcat -d > artifacts/logcat.txt || true
      - uses: actions/upload-artifact@v4
        if: always()
        with:
          name: device-api${{ matrix.api }}
          path: |
            screenshot-api*.png
            artifacts/**
            android/build/reports/androidTests/**
            android/build/outputs/androidTest-results/**
          if-no-files-found: ignore

  cross-check:
    needs: [device]
    runs-on: ubuntu-24.04
    timeout-minutes: 10
    steps:
      - uses: actions/checkout@v4
      - name: Build upstream par2
        run: |
          cmake -S . -B build-host -DCMAKE_BUILD_TYPE=Release \
            -DPAR2_BUILD_TOOL=ON -DPAR2_BUILD_TESTS=OFF
          cmake --build build-host -j"$(nproc)"
      - uses: actions/download-artifact@v4
        with:
          pattern: device-api*
          path: artifacts
          merge-multiple: true
      - name: Verify app output with upstream par2
        run: |
          find artifacts -name '*.par2' -print
          for f in $(find artifacts -name '*.par2'); do
            build-host/par2 verify "$f"
          done
```

**要点**

- 模拟器只在必要时跑：PR 加 `device` label（AI 在涉及 JNI/存储/服务的 PR 上自动加），或合入 main。
- `cross-check` 自己编一次上游 `par2`（约 3 分钟），不依赖其他 workflow 的产物，保持自包含。
- 测试内把 E2E 产物写到 App 外部私有目录 `.../files/e2e/`，CI 用 `adb pull` 取出，再交给上游 CLI 校验。
- 失败时 artifacts 里一定有 logcat + 报告 + 截图；AI 先看这三样，再决定改代码还是改测试。
- 示例里的 Actions 用 tag 便于阅读；M0 落盘时全部改为 commit SHA（见 §9）。

---

## 5. `release.yml`

```yaml
name: release
on:
  push:
    tags: ['v*']
permissions:
  contents: write
jobs:
  release:
    runs-on: ubuntu-24.04
    timeout-minutes: 30
    environment: release          # 需要人工批准；Secrets 只在这里可用
    steps:
      - uses: actions/checkout@v4
        with: { fetch-depth: 0 }
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '17' }
      - uses: android-actions/setup-android@v3
        with:
          packages: >-
            platforms;android-36
            build-tools;36.0.0
            ndk;28.2.13676358
            cmake;3.22.1
      - uses: gradle/actions/setup-gradle@v4
      - name: Decode keystore
        env:
          KEYSTORE_BASE64: ${{ secrets.KEYSTORE_BASE64 }}
        run: echo "$KEYSTORE_BASE64" | base64 -d > "$RUNNER_TEMP/release.jks"
      - name: Build signed artifacts
        env:
          KEYSTORE_FILE: ${{ runner.temp }}/release.jks
          KEYSTORE_PASSWORD: ${{ secrets.KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${{ secrets.KEY_ALIAS }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
        run: |
          export SOURCE_DATE_EPOCH=$(git log -1 --format=%ct)
          ./gradlew --no-daemon :android:assembleRelease :android:bundleRelease
          APK=$(ls android/build/outputs/apk/release/*.apk | head -1)
          "$ANDROID_HOME"/build-tools/36.0.0/apksigner verify --verbose --print-certs "$APK"
          "$ANDROID_HOME"/build-tools/36.0.0/zipalign -c -P 16 -v 4 "$APK"
          sha256sum "$APK" android/build/outputs/bundle/release/*.aab > SHA256SUMS
      - name: Publish GitHub Release
        env:
          GH_TOKEN: ${{ github.token }}
        run: |
          gh release create "$GITHUB_REF_NAME" \
            android/build/outputs/apk/release/*.apk \
            android/build/outputs/bundle/release/*.aab \
            SHA256SUMS \
            --title "$GITHUB_REF_NAME" --generate-notes
```

**发布清单（人工/CI 双检查）**

- `LICENSE`/`COPYING`/`NOTICE` 在仓库与 Release 源码包中。
- APK 的 `applicationId`、版本号、签名证书指纹与预期一致。
- `apkanalyzer` 确认 ABI 只有 `arm64-v8a`/`x86_64`，无多余 `.so`。
- Release 说明含“对应源码 commit / 上游版本 / 已知问题”。
- F-Droid 暂缓；`release/dist` 的接口保留，等产品稳定后再接（不在 v1 验收内）。

---

## 6. `nightly.yml`

```yaml
name: nightly
on:
  schedule:
    - cron: '0 18 * * *'      # 02:00 Asia/Shanghai
  workflow_dispatch:
jobs:
  matrix-device:
    runs-on: ubuntu-24.04
    timeout-minutes: 90
    strategy:
      fail-fast: false
      matrix:
        api: [26, 30, 34, 36]
    # ...与 ci-device 相同的 emulator 步骤，跑全量场景与截图
  upstream-sync:
    runs-on: ubuntu-24.04
    steps:
      - uses: actions/checkout@v4
        with: { fetch-depth: 0 }
      - run: |
          git remote add upstream https://github.com/Parchive/par2cmdline.git
          git fetch upstream --tags
          echo "latest upstream: $(git describe --tags $(git rev-list --tags --max-count=1))"
  benchmark:
    runs-on: ubuntu-24.04
    # 1GB 稀疏文件 + 10% 冗余，记录 MB/s、峰值内存到 benchmark.json
```

- 夜间失败 → `gh issue create` 自动开 issue（`issues: write`），附 run URL 和失败步骤。
- API 26 的模拟器镜像较老/启动慢；如果 runner 不支持，降级为 API 30 起，minSdk 26 由 lint 保证。
- 基准结果只做趋势，不作为硬门禁（共享 runner 噪声大）；真机性能由你抽样确认。

---

## 7. 缓存、时间与成本

| 项 | 做法 |
|---|---|
| Gradle | `gradle/actions/setup-gradle@v4`，PR 只读缓存 |
| SDK/NDK | runner 镜像通常预装；`setup-android` 只补缺失包；M0 probe 后固定版本 |
| 上游构建 | 30s 左右，不缓存，避免“缓存掩盖问题” |
| 模拟器 | 最贵；PR 用 label 触发，main/夜间全跑 |
| 并发 | 同 ref 取消旧 run；矩阵 `fail-fast: false` 保留全部诊断 |
| 路径过滤 | 纯文档改动只跑 `knowledge`；代码改动跑全 fast lane |
| 超时 | fast 各 job 5–25 min；device 40 min；夜 90 min |
| 成本 | public repo 免费；private 按分钟计，设备矩阵是主要开销 |

**目标基线**

- `knowledge` ≤ 1 min
- `native-host` ≤ 3 min
- `android` ≤ 10 min（冷缓存；热缓存 5–6 min）
- `device` ≤ 25 min（单 API）
- 一次“改一行 Kotlin”的完整反馈 ≤ 12 min

---

## 8. AI 在无本地构建下的工作循环

```text
① git pull main；读 AGENTS.md / MODULES.md / 相关 maps+decisions
② 写 3 行任务卡：交付物 / “完成”长什么样 / 第一个 ground-truth 检查
③ 建分支 ai/<issue>-<slug>；改代码；git diff 自审
④ 本地只跑纯文本检查（可选）：python3 scripts/check_knowledge.py
⑤ 结构化提交；push（用 gh 凭据，确保能触发 Actions）
⑥ gh pr create / gh pr checks --watch
⑦ 失败：gh run view --log-failed → 只读失败步骤 → 修 → push
   同一假设连续失败 2 次 → 停，换假设或问人
⑧ 绿：gh run download 取截图/APK/报告 → 审查 → 贴 run URL 到 PR
⑨ 合并；刷新受影响的地图；在 docs/rounds 记 5–10 行
```

### 8.1 常用命令

```bash
# 看 PR 检查（失败会非零退出）
gh pr checks --watch

# 列出最近 run
gh run list --limit 10

# 只看失败步骤的日志（最省 token）
gh run view <run-id> --log-failed

# 下载产物（截图/APK/测试报告）
gh run download <run-id> -n device-api34 -D /tmp/artifacts
gh run download <run-id> -n android-debug -D /tmp/artifacts

# 手动触发设备测试（PR 没加 label 时）
gh workflow run ci-device.yml -f pr=<number>

# 重跑失败 job
gh run rerun <run-id> --failed
```

- **日志读取纪律**：先 `--log-failed`；仍不够再 `gh run view <id> --log | grep -n -A40 -B5 '<error>'`；禁止把整份日志灌进上下文。
- **截图审查**：`read_image` 看下载的 PNG；对比基线，不凭想象。
- **APK 验收**：把 artifact 链接发给用户；真机安装由用户完成。

### 8.2 GITHUB_TOKEN 的坑

用仓库自带 `GITHUB_TOKEN` 推送产生的 `push` 事件**不会触发新的 workflow**（防递归）。因此：

- AI 本地 push 用 `gh` 的 OAuth 凭据（`gh auth setup-git`），不要用 `GITHUB_TOKEN`。
- 若某次 push 后没看到 run：`gh workflow run ci-fast.yml --ref <branch>` 手动触发。
- CI 内部用 `GITHUB_TOKEN` 做的提交/发布，不要指望它再触发下游 workflow；需要时用 `workflow_dispatch`/`repository_dispatch`。

### 8.3 失败分诊（先分类，再改代码）

| 现象 | 先查 | 常见根因 |
|---|---|---|
| Gradle 配置失败 | 版本目录/AGP-JDK 兼容 | JDK 17 vs AGP、`compileSdk` 未安装 |
| NDK/CMake 失败 | `jni/CMakeLists.txt`、NDK 版本、`add_subdirectory` | 路径、C++ 标准、16KB flag |
| JNI crash | logcat 的 `Fatal signal`/`JNI DETECTED ERROR` | 线程未 attach、局部引用溢出、异常穿透 |
| 仪器测试超时 | 模拟器启动、`connectedAndroidTest` 日志 | 冷启动慢、动画、权限弹窗 |
| 交叉校验失败 | `par2 verify` 输出、产物路径 | 输出目录/卷文件命名、编码 |
| 知识检查失败 | 脚本输出的文件/规则 | 地图超预算、行号引用、模块路径不存在 |

---

## 9. 密钥、权限与供应链

- 默认 `permissions: contents: read`；release 才 `contents: write`。
- `release` environment 配 required reviewers；Secrets 只在该 environment 可用。
- 签名密钥只进 Secrets：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`；解码到 `$RUNNER_TEMP`，job 结束即销毁。
- 不用 `pull_request_target` 跑带 Secrets 的代码；PR 工作流不接触签名。
- Actions 按 **commit SHA** pin；Dependabot/Renovate 每周提 PR；新 action 需人工 review。
- Gradle 依赖校验：`gradle/verification-metadata.xml` + 版本目录锁定；禁止 `+`/`SNAPSHOT`。
- 构建产物 `SHA256SUMS`；Release 附源码；不提交预编译 `.so`，任何人可从源码复现。

---

## 10. 可复现构建（发布前置）

- 固定：JDK 17、Gradle wrapper、AGP、Kotlin、Compose BOM、NDK `28.2.13676358`、CMake `3.22.1`。
- `gradle/wrapper/gradle-wrapper.properties` 用 `distributionSha256Sum`。
- `SOURCE_DATE_EPOCH` 取 tag 的 commit 时间；避免把构建时间写进 `BuildConfig`。
- 不提交预编译 `.so`；`libpar2` 由 CI 从上游源码编。
- 文档：`docs/release/reproducible.md`，记录两次干净构建的 SHA256 对比方法。
- 发布说明记录：上游 commit、NDK/CMake/AGP/Gradle 版本、两次干净构建的 SHA256。

---

## 11. 本地允许 / 禁止清单

| 允许 | 禁止 |
|---|---|
| 编辑源码/文档 | 安装 SDK/NDK/CMake/Gradle |
| `git`、`gh` | 运行 `./gradlew`、`cmake`、`ndk-build` |
| `grep`/`read`/`rg` 文本检索 | 启动模拟器/`adb`（除非你明确接了真机） |
| `python3 scripts/check_*.py`（仅标准库） | `pip install`、Docker、任何构建容器 |
| 查看 CI 日志/下载 artifact | 用本地构建结果替代 CI 结论 |

> 唯一例外：你明确要求“临时本地验证”并批准时；验证完立即清理，并在 `docs/milestones.md` 记录原因。

---

## 12. M0 `runner-probe.yml` 检查项

```yaml
name: runner-probe
on: workflow_dispatch
jobs:
  probe:
    runs-on: ubuntu-24.04
    steps:
      - run: |
          echo "cmake: $(cmake --version | head -1)"
          echo "java: $(java -version 2>&1 | head -1)"
          echo "sdk: $ANDROID_HOME"
          echo "kvm: $(ls -l /dev/kvm || echo none)"
          echo "cpu: $(nproc)"; free -h
          ls "$ANDROID_HOME/ndk" || true
      - uses: reactivecircus/android-emulator-runner@v2
        with:
          api-level: 34
          target: google_apis
          arch: x86_64
          script: adb shell getprop ro.build.version.sdk
```

**必须在 M0 得到答案**

1. runner 预装 CMake 版本 ≥ 3.16？
2. `/dev/kvm` 可用？模拟器启动耗时？
3. 预装 NDK 版本；`28.2.13676358` 是否可直接用/需下载？
4. API 36 的 `google_apis;x86_64` 镜像是否存在？
5. `./gradlew` 在 JDK 17 下能否直接跑（wrapper 校验）？

> 这五个答案决定后续 workflow 的版本 pin；不要凭记忆写死。
