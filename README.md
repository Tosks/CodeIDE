# Code IDE

一个跑在 Android 平板上的 **C / C++11 刷题 IDE**，为 ACM / 算法竞赛场景从零手写。

纯 Java，无 Kotlin、无 Compose。App 内置可执行的 `clang` 工具链与真实 shell 终端，**不需要安装 Termux**、不需要 root，装好 APK 点一次「配置」就能离线编译运行。

```
界面：编辑器风的深色三栏，48dp 图标栏 + 40dp 页签 + 44dp 底栏
编译：真 clang 21 + libc++，-std=c++11 -O2
判题：填标准输出，运行即返回 AC / WA / RE / TLE
```

---

## 功能

**编辑器**

- Sora Editor + TextMate 语法，C / C++ 高亮、行号、括号配对高亮、代码缩放
- 回车自动缩进：继承当前缩进，行尾是 `{` 再进一级，紧随的 `}` 自动落回外层
- 括号与引号自动补全：`{` `(` `[` `"` `'` 自动成对，光标居中；再输右闭合符直接跳过；选中文本时自动包裹
- 代码格式化：优先调用工具链里的 `clang-format`（LLVM 风格、4 空格、不折行），失败时回退内置缩进器；格式化后光标位置保持不变
- 多标签编辑，**长按标签可拖拽排序**，标签上显示未保存标记
- 撤销 / 重做 / 查找替换 / 字号调节
- 底部符号栏：常用 C/C++ 符号与 `->` `::` `<=` `&&` 等组合运算符，点按即可插入，和键盘输入一样享受括号/引号配对；工具栏「符号」按钮或符号栏右侧「×」可随时开关，**平板默认关闭、手机默认开启**，状态会被记住

**编译与运行**

- 一键编译运行，编译 30 s、单样例 3 s 超时保护
- 多组样例，每组可填「标准输入」与「标准输出」
- 填了标准输出就会自动判题：忽略行尾空格与末尾空行，输出不一致时给出**第一处差异行**，并汇总「2/3 AC」
- 编译错误解析成问题列表，点击跳转到对应行列
- 内置 `<bits/stdc++.h>`（万能头），可直接粘贴洛谷 / Codeforces 的模板代码

**终端**

- App 内真实 `/system/bin/sh`，继承工具链 PATH，可直接 `clang++`、`./a.out`
- 命令历史、Ctrl+C 中断、清屏、重开

**环境**

- 一键安装编译环境：自动解析 `Depends` 依赖闭包、下载、SHA-256 校验、解包
- 国内镜像：清华 TUNA → 中科大 USTC → 北外 BFSU → Termux 官方，失败自动切换
- 安装完成自动跑自检，日志出现 `CODEIDE_OK 1 42` 即表示整条链路可用

---

## 界面

界面按「工具栏 + 页签 + 内容 + 状态栏」四段组织，深浅两套配色共用同一套尺寸：线条 0.5dp、控件直角、图标 18dp 线性描边、按压统一走水波纹。

| 区域 | 高度 | 内容 |
| --- | --- | --- |
| 顶栏 | 48dp | 左：菜单（文件栏开关）、`Code IDE` 与工作区名；右：撤销、重做、查找、保存、运行（强调色，运行中变红方块）、设置 |
| 动作条 | 40dp | 横向滑动的文字动作：格式化、全部运行、样例、符号、查找替换、新建、工作区、终端、环境、字号 −/+ |
| 页签栏 | 40dp | 已打开文件，选中项与编辑区同色并带 2dp 强调色下划线，长按可拖拽排序 |
| 左栏 | 248dp | 资源管理器，SAF 工作区文件树，选中行用 `#243750`，可新建与刷新 |
| 中间 | 自适应 | 多标签编辑器，行号槽与编辑区同底色 |
| 右栏 | 300dp | 样例面板：样例切换、名称、标准输入、标准输出、填入并运行、删除、收起 |
| 输出面板 | 44dp 头 + 内容 | 输出 / 问题 / 编译日志 / 终端，页签带指示条，头右侧为复制与收起 |
| 符号栏 | 46dp | 横向滑动的常用符号键，右侧 `×` 关闭 |
| 状态栏 | 44dp | 当前文件、clang 状态、字号；右侧「输出 / 终端」快捷入口，点击左侧文字可打开环境面板 |

调色板与参考的编辑器风格对齐：

| 用途 | 深色 | 浅色 |
| --- | --- | --- |
| 编辑区 / 面板 | `#1E1E1E` | `#FFFFFF` |
| 工具栏 / 侧栏 | `#252526` | `#F3F5F8` |
| 分隔线 | `#3C3D41` | `#E1E5EA` |
| 正文 / 次要文字 | `#ECEFF3` / `#ABB2BF` | `#202631` / `#5C697C` |
| 强调色 | `#69AEFF` | `#1465D4` |
| 选中行 | `#243750` | `#E9F2FF` |

设置页（顶栏齿轮）可切换「跟随系统 / 深色 / 浅色」、行号、自动换行、字号（10–30）与底部符号栏；改动即时生效，回到主界面会自动重建。切换浅色主题时编辑器会一并换成 Light+ 配色。

窄屏（< 560dp）默认收起左右栏，用顶栏菜单调出；横竖屏切换会重新选择布局。

## 快捷键

| 按键 | 作用 |
| --- | --- |
| `Ctrl + S` | 保存 |
| `Ctrl + Enter` | 运行当前样例 |
| `Ctrl + F` | 查找 / 替换 |
| `Ctrl + Shift + A` 或 `Shift + Alt + F` | 格式化文档 |
| `Ctrl + \`` | 打开终端 |
| `Ctrl + +` / `Ctrl + -` | 字号增减 |
| `Ctrl + 0` | 字号复位 |
| `Shift + 方向键` | 逐字符 / 逐行选中 |
| `Ctrl + Shift + ←/→` | 按单词选中 |
| `Ctrl + ←/→` | 按单词移动光标 |
| `Ctrl + Shift + Home/End` | 选中到文件头 / 文件尾 |

---

## 快速开始

1. 安装 `CodeIDE-v1.0.2.apk`（允许「安装未知来源应用」）。
2. 首次启动点「一键配置编译环境」，选镜像（默认清华 TUNA），下载约 82 MB，解压约 350 MiB。
3. 等待自检完成，日志出现 `自检通过：CODEIDE_OK 1 42`。
4. 点「选择共享工作区」，选内部存储的 `Documents/CodeIDE` 目录（没有就新建一个）。
5. 打开 `main.cpp`，在右侧填样例，点「运行」。

终端里可以自己验证工具链：

```sh
clang++ --version
clang++ -std=c++11 -O2 main.cpp -o a && ./a
```

---

## 环境要求

| 项 | 值 |
| --- | --- |
| minSdk | 26（Android 8.0） |
| targetSdk | 28 |
| compileSdk | 35 |
| 架构 | arm64-v8a 为主，支持 arm / x86 / x86_64 |
| 磁盘 | 工具链约 350 MiB，另需源码与构建临时空间 |

### 为什么 targetSdk 是 28

Android 10 起，`targetSdk >= 29` 的应用被 SELinux 禁止执行自身数据目录下的可执行文件，而本 App 需要直接运行解包出来的 `clang`。Termux 同样停留在 28 才能运行本地二进制。

代价是：**只能侧载，不能上架 Google Play**，且在新系统上需要手动授予「安装未知应用」权限。

---

## 构建

需要 JDK 17 与 Android SDK（platform 35、build-tools 35.0.0）。

```sh
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk

./gradlew testDebugUnitTest assembleRelease
```

产物：`app/build/outputs/apk/release/app-release-unsigned.apk`

自行签名：

```sh
$ANDROID_HOME/build-tools/35.0.0/zipalign -f -p 4 \
  app-release-unsigned.apk app-release.apk

$ANDROID_HOME/build-tools/35.0.0/apksigner sign \
  --ks your.keystore --ks-key-alias your_alias \
  --out CodeIDE-v1.0.0.apk app-release.apk
```

`local.properties` 里的 `sdk.dir` 请按本机填写，该文件已在 `.gitignore` 中。

---

## 测试

```sh
./gradlew testDebugUnitTest
```

覆盖纯逻辑部分，共 13 个用例：

- `AutoIndentTest` —— 回车缩进规则、括号跳过判定
- `JudgeTest` —— 输出比对、行尾空格归一化、首个差异行定位
- `DiagnosticsParserTest` —— clang 诊断解析
- `UniversalHeaderTest` —— 万能头 `#if/#endif` 配平、每条 include 都有守卫

UI 与编译链路依赖真机，需手工验证：环境自检、样例判题、终端交互、标签拖拽。

---

## 源码结构

```
app/src/main/
├── java/com/acmpad/ide/
│   ├── MainActivity.java        三栏 UI、样例、运行调度、环境对话框、快捷键
│   ├── AcmCodeEditor.java       CodeEditor 子类：自动缩进、括号配对、组合键选区
│   ├── AutoIndent.java          缩进规则（纯函数，可单测）
│   ├── EditorController.java    Sora + TextMate 初始化、格式化回写
│   ├── CodeFormatter.java       clang-format 调用 + 内置缩进器兜底
│   ├── Judge.java               AC / WA / RE / TLE 判定
│   ├── LocalRunner.java         本机编译、运行、自检
│   ├── TerminalSession.java     shell 进程、信号、输出泵
│   ├── TerminalView.java        终端界面与 ANSI 过滤
│   ├── Workspace.java           SAF 工作区读写
│   ├── SampleStore.java         样例与设置持久化
│   ├── DiagnosticsParser.java   clang 诊断 → 问题列表
│   ├── Ui.java                  颜色、控件工厂、涟漪
│   ├── SymbolBar.java           底部符号栏（常用符号列表与按键）
│   ├── Models.java              数据模型
│   ├── TermuxRunner.java        旧版 Termux 后端（仅作兼容回退）
│   └── toolchain/
│       ├── RepoIndex.java           APT 索引抓取与依赖解析
│       ├── ToolchainInstaller.java  多镜像下载、校验、安装编排
│       ├── DebExtractor.java        ar + tar(+xz) 纯 Java 解包
│       ├── Toolchain.java           路径、环境变量、兼容链接、自检
│       └── UniversalHeader.java     生成 bits/stdc++.h
├── assets/textmate/            C / C++ 语法与 Dark+ 主题（严格 JSON）
└── res/                        主题、颜色、图标
```

### 几个关键实现

**工具链安装**
从 APT 仓库拉 `dists/stable/main/binary-<abi>/Packages.gz`，解析 stanza 后 BFS 展开 `Depends` / `Pre-Depends`（含 `libllvm (= 21.1.8-3)` 这类版本约束），得到 15 个包、约 82 MB 的闭包。

**deb 解包**
Android 没有 `xz`，所以 `ar` 容器与 `tar` 都是手写的：512 字节块补齐、PAX / GNU 长文件名、硬链接、符号链接、权限位，`data.tar.xz` 交给纯 Java 的 `org.tukaani:xz`。调试中踩过两个坑：`ar` 的成员长度是十进制而 tar 是八进制；tar 条目按 512 字节块补齐而不是只补奇数字节。

**sysroot 重定位**
Termux 的 clang 把搜索路径硬编码成 `<sysroot>/usr/include`，而我们的前缀是 `toolchain/usr`，会被解析成 `toolchain/usr/usr/...`。解决办法是建镜像符号链接 `usr/usr/include → ../include`，同时在命令行显式补 `-isystem` / `-L` / `-B`，旧安装也无需重装即可自愈。

**终端**
不用 `setsid`（它会 fork 后立即退出，导致 `Process` 句柄失效），直接 `ProcessBuilder("/system/bin/sh")`；Ctrl+C 通过 `android.os.Process.sendSignal` 打进程，停止时递归扫 `/proc/<pid>/stat` 的 ppid 做整棵进程树 kill。所有输出统一回主线程渲染。

---

## 常见问题

**编译报 `'iostream' file not found`**
工具链没装好或 sysroot 链接损坏。点状态栏打开环境面板，重新执行一次安装/修复；或删除 App 数据后重装环境。

**报 `bits/stdc++.h' file not found`**
万能头由 App 每次启动时写入 sysroot，若仍报错，确认工具链已安装且自检通过。

**终端一点就闪退**
1.0.0 之前的版本有子线程直接 `setText` 的崩溃，现已修复，请升级。

**安装时提示「应用未安装」或版本降级**
旧测试版的 versionCode 高于 1.0.0 时需先卸载旧版再安装。

**`Ctrl` 组合键没反应**
需要外接物理键盘或带 Ctrl 键的蓝牙键盘；软键盘不支持组合键。

---

## 已知限制

- 面向**单文件**竞赛题：无 CMake / Make，无多文件工程编译
- 无 clangd 实时语义诊断、无调试器、无代码补全列表
- 括号配对是纯文本规则，字符串与注释内的括号同样会补全
- `__gnu_pbds`、`ext/rope` 等 GCC 私有扩展不可用（libc++ 不提供）
- 本地执行不是安全沙箱，只运行自己信任的代码
- 首次安装需要网络，纯 Java 解包在平板上约一分钟

---

## 许可

本项目代码采用 [PolyForm Noncommercial License 1.0.0](LICENSE)：**禁止商业使用**。

可以做的事：个人学习、刷题、课程作业、实验室与研究项目、社团与学校内部工具、fork 后自行修改、二次分发（保留版权与许可证原文）。

不可以做的事：把本项目或其修改版打包售卖、放进付费课程或付费软件、用于任何以营利为目的的产品或服务。

需要商业授权请开 issue 联系作者。注意：MIT 时期的 `v1.0.0` 提交与 Release 仍按 MIT 授权，已经获得该版本的副本不受本许可影响。

## 第三方与许可

详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

- Sora Editor（LGPL-2.1）
- VS Code 的 C/C++ TextMate 语法与 Dark+ 配色（MIT）
- AndroidX DocumentFile（Apache-2.0）
- XZ for Java（Public Domain）
- clang / lld / libc++ 等工具链按用户指令从 Termux 镜像下载，不随 APK 分发

本仓库的应用代码以 PolyForm Noncommercial 1.0.0 许可发布，见 [LICENSE](LICENSE)。第三方组件各自保留其原有许可，不因本项目许可而改变。

包名保留为 `com.acmpad.ide`，属于历史命名，不影响使用；改名会导致已安装版本无法覆盖升级。

---

## 版本

**1.1.0** —— 界面整体重做：新配色、48dp 图标栏、40dp 页签、44dp 底栏、线性图标、设置页与浅色主题；变更记录见 [CHANGELOG.md](CHANGELOG.md)。