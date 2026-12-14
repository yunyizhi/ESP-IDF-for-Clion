# 打开已有 ESP-IDF CMake 项目：拦截与初始化向导 实施文档

> 状态：设计稿，已入库待实施。对应需求：`docs/open-idf-project.md`。
> 目标版本：0.9.x（CLion 2026.3，pluginSinceBuild=263）。

## 1. 需求拆解

| # | 需求 | 落点 |
|---|------|------|
| 1 | 打开 CMake 项目时拦截，读根 CMakeLists.txt 判定是否 IDF 项目 | IDE 打开目录的 `projectOpenProcessor` 扩展点 |
| 2 | 已经 CMake 加载/设置过的项目正常跳过 | `canOpenProject` 中加入"已配置"判定 |
| 3 | 若 `sdkconfig.defaults` 已含 target，则默认选中 | 打开前解析 sdkconfig*，预选 Target 下拉框 |
| 4 | 用户选工具链 + Target；build 目录默认 `build` 且只读，勾选后才能编辑 | 独立 DialogWrapper + 复用现有工具链下拉框 |

## 2. 可行性结论

| 需求 | 可行性 | 置信度 | 依据 |
|------|--------|--------|------|
| 1 拦截打开 | 可行 | 高 | 平台 EP `com.intellij.projectOpenProcessor` 支持第三方注册，按 order 取第一个 `canOpenProject=true` 的处理器；CMake 处理器 id 为 `CMakeProjectOpenProcessor`，`order="first"`，我们注册 `order="before CMakeProjectOpenProcessor"` 抢在它前面 |
| 2 已配置跳过 | 可行 | 高 | 纯文件判定：`.idea/cmake.xml`（CMake 共享配置存储，已由 CMake 插件 jar 字符串确认）/ `.idea/espidf_settings.xml` / `build/CMakeCache.txt` |
| 3 sdkconfig 解析 | 可行 | 高 | 纯文本；`CONFIG_IDF_TARGET` 在 sdkconfig 中带引号，在 sdkconfig.defaults 中可带可不带 |
| 4 向导 UI | 可行 | 高 | 工具链下拉框 `IdfToolchainCombBox` 可直接复用；Target 列表来自 `systemConf.properties`；build 目录用 `JTextField + JCheckBox` |

**结论：四项均可行，不需要改 CMake 插件本身。** 真正的技术风险不在"能不能拦截"，而在"配置什么时候生效"（见 §6.4 与 §9 的 P0 验证项）。

### 关键验证过的 API 事实

1. 扩展点定义：`lib/intellij.clion.main.nolang.jar` 中
   `<extensionPoint qualifiedName="com.intellij.projectOpenProcessor" interface="com.intellij.projectImport.ProjectOpenProcessor" dynamic="true"/`
2. CMake 处理器注册：`plugins/cmake/lib/cmake.jar` 的 plugin.xml 第 249 行
   `<projectOpenProcessor id="CMakeProjectOpenProcessor" implementation="com.jetbrains.cidr.cpp.cmake.CMakeProjectOpenProcessor" order="first"/`
3. 选择逻辑：`ProjectOpenProcessor.Companion.getImportProvider` → `EXTENSION_POINT_NAME.findFirstSafe(...)`，**只取第一个**，因此控制 order 即可确定优先级，不会弹"选择打开方式"。
4. CMake 判定任何目录：`CidrProjectOpenProcessor.canOpenProject` 实际调用 `ProjectOpenFileHelper.isSupportedFile`，CMake 子类先用 `findSupportedSubFile` 找 CMakeLists.txt，所以**任何 CMake 项目都会被 CMake 处理器接管**——我们必须更早返回 true。
5. `CMakeSettings.Profile` 提供 `withToolchainName / withGenerationDir / withGenerationOptions / withEnvironment / withName`，是现有新建流程已在用的 API（`GeneratorActions.java:130-133`）。
6. `CMakeWorkspace.linkCMakeProjectAsync(File)` 与 `cancelActiveReload()`、`scheduleReload()` 均为 public。
7. `ProjectManagerListener.projectOpened(Project)` 仍是默认方法，可注册为 application listener。
8. `ProjectOpenProcessor.openProjectAsync(VirtualFile, Project, boolean, Continuation)` 是唯一需要实现的打开方法；3 参版本默认委托给它。**Java 侧可用"尾调用委托"实现**（见 §6.2）。

## 3. 现有代码盘点

| 位置 | 作用 | 本次如何用 |
|------|------|-----------|
| `project/generator/toolchain/IdfProjectGenerator.java` | 新建项目向导入口（DirectoryProjectGenerator） | 不动；仅参考 |
| `project/generator/toolchain/IdfProjectSettingsStep.java` | 向导面板：工具链、Target、IDF Path | UI 复用/抽取 |
| `project/generator/toolchain/IdfToolchainCombBox.java` | 工具链下拉（含缓存、非 IDF 过滤） | 直接复用 |
| `project/generator/GeneratorActions.java:126-160` | 设置 profile + `linkCMakeProject` + 建调试配置 | 打开流程复用同一套"应用配置"逻辑 |
| `state/IdfProjectConfigComponent.java:98-110` | `getCmakeBuildDir()` 返回 `generationDir.getName()` | **有隐患**：非扁平 build 目录会取错，见 §6.8 |
| `util/EspIdfProjectUtil.java:91-104` | `getBuildOutDir()` 同样返回 `getName()` | 同上 |
| `state/EspIdfCMakeStatusListener.java` / `CMakeStateListener.java` | CMake 重载完成/设置变化后刷新 IDF profile 列表 | 不动 |
| `resources/org-btik-esp-idf/conf/systemConf.properties:13` | `idf.targets.last` 芯片列表 | Target 下拉数据源 |
| `resources/META-INF/plugin.xml` | 扩展点注册 | 新增 2 个扩展 |

## 4. 总体流程

```
用户 Open Directory
        │
        ▼
[IdfProjectOpenProcessor.canOpenProject]
        │ 根 CMakeLists.txt 含 IDF 特征?
        ├─ 否 ──────────────────────────────► 交回默认/CMake 处理器（BK7258 等）
        │ 是
        ▼
已配置? (.idea/cmake.xml | espidf_settings.xml | build/CMakeCache.txt)
        ├─ 是 ──────────────────────────────► 跳过，普通打开
        │ 否
        ▼
[弹窗] 工具链 / Target / build 目录
        │ 取消 ────────────────────────────► 按普通 CMake 打开（不写配置）
        │ 确定
        ▼
PendingOpenConfig 服务登记(basePath → 配置)
        │
        ▼
尾调用 CMakeProjectOpenProcessor.openProjectAsync(...)   ← 仍走 CLion 原生打开流程
        │
        ▼
ProjectManagerListener.projectOpened(project)
        │ 取出 pending 配置
        ▼
setCache(toolchain env) → CMakeSettings.setProfiles(idf profile) → updateProfile("idf")
        │
        ▼
CMake workspace 初始化（用我们的 profile 首次 configure）
```

## 5. 新增模块与文件

```
src/main/java/org/btik/espidf/project/open/
├── IdfProjectOpenProcessor.java     // EP 实现：canOpenProject + openProjectAsync
├── IdfProjectOpenDetector.java      // 根 CMakeLists 判定、已配置判定
├── IdfSdkconfigDefaults.java        // sdkconfig/sdkconfig.defaults 解析（纯函数，可单测）
├── IdfOpenProjectConfig.java        // 待生效配置模型
├── IdfOpenProjectConfigService.java // application service：ConcurrentHashMap<basePath, config>
├── IdfOpenProjectDialog.java        // DialogWrapper
├── IdfOpenProjectPanel.java         // 表单面板（工具链/Target/build 目录）
└── IdfProjectOpenConfigurator.java  // ProjectManagerListener，projectOpened 时应用配置
```

建议把 CMake 相关调用集中到一个 `IdfCmakeBridge`，隔离 `com.jetbrains.cidr.*` 内部 API，未来 CLion 升级只改一处。

## 6. 详细设计

### 6.1 IDF 项目判定（IdfProjectOpenDetector）

`canOpenProject(VirtualFile file)`：

1. `file` 若为文件则取 `getParent()`；必须 `isDirectory()`。
2. 定位根 `CMakeLists.txt`：`dir.findChild("CMakeLists.txt")`；不存在返回 false（不递归扫描，避免打开父目录误判；v1 只认根 CMakeLists）。
3. 读取全文（限制 64KB，`VfsUtilCore.loadText`，读锁中执行），任一特征即判定：
   - `(?i)include\\s*\\(\\s*\\$ENV\\{IDF_PATH\\}[^)]*project\\.cmake`
   - `(?i)\\bidf_build_process\\s*\\(`
   - `(?i)\\bidf_component_register\\s*\\(`（少数项目把组件注册写在根文件）
   - 兼容 `include(${IDF_PATH}/tools/cmake/project.cmake)` 与 `set(ENV{IDF_PATH} ...)` 后再 include 的写法
4. 辅助判据（仅日志/打分用，不单独成立）：存在 `main/CMakeLists.txt` 且含 `idf_component_register`，或存在 `sdkconfig.defaults`。
5. `isProjectFile(file)` 返回 false（只处理目录）。

注意：`canOpenProject` 在打开目录早期被调用（可能非 EDT），只做轻量 VFS 读，禁止执行进程、禁止弹窗、禁止 modal 进度。

### 6.2 拦截与委托打开（IdfProjectOpenProcessor）

```java
@Override
public boolean canOpenProject(@NotNull VirtualFile dir) {
    return IdfProjectOpenDetector.isIdfProject(dir)
        && !IdfProjectOpenDetector.isAlreadyConfigured(dir)
        && IdfOpenProjectSettings.isInterceptionEnabled(); // 可关闭
}

@Override
public @Nullable Object openProjectAsync(@NotNull VirtualFile dir,
                                         @Nullable Project projectToClose,
                                         boolean forceOpenInNewFrame,
                                         @NotNull Continuation<? super Project> continuation) {
    IdfOpenProjectConfig cfg = showDialogOnEdt(dir);           // invokeAndWait
    if (cfg != null) {
        IdfOpenProjectConfigService.getInstance().put(dir.getPath(), cfg);
    }
    // 尾调用：把平台 continuation 直接交给 CMake 处理器
    ProjectOpenProcessor cmake = IdfCmakeBridge.getCMakeOpenProcessor();
    return cmake.openProjectAsync(dir, projectToClose, forceOpenInNewFrame, continuation);
}
```

**委托细节（重要）**

- 不能通过 `getImportProvider(dir)` 取 CMake 处理器（会再次命中我们自己）。做法：遍历 `ProjectOpenProcessor.EXTENSION_POINT_NAME.getExtensionList()`，筛 `instanceof CMakeProjectOpenProcessor` 并静态缓存。属内部类，但本插件已直接使用 `CMakeWorkspace/CMakeSettings`，可接受。
- 尾调用合法性：suspend 方法在 Java 中就是普通方法；把**平台传进来的 continuation** 原样传给 CMake 的 suspend 方法并返回其结果（`Project` 或 `COROUTINE_SUSPENDED`），语义等价于"本方法不挂起，由被调用者继续完成"。不阻塞线程、不自己调 `openProject`。
- 取消语义（已定）：取消 = 不登记配置 + 正常委托打开，即"这次不做配置，按普通 CMake 项目打开"。不采用返回 `null` 中止打开的方式（平台行为未文档化）。
- `canImportProjectAfterwards()` 返回 false；`lookForProjectsInDirectory()` 返回 false。

### 6.3 待生效配置模型

```java
class IdfOpenProjectConfig {
    String basePath;          // 项目根绝对路径
    String envFile;           // 工具链激活脚本（CPPToolchains.Toolchain.getEnvironment()）
    String toolchainName;     // 写入 profile.toolchainName
    String target;            // esp32s3 ...
    String buildDir = "build";
    String profileName = "idf";
    boolean targetFromConfig; // true 表示 target 来自 sdkconfig*，不追加 -DIDF_TARGET
}
```

存 application 级 service（`ConcurrentHashMap`），key 用 `Path.toRealPath`（失败退回 `toAbsolutePath`）。`projectOpened` 消费后立即移除，避免下次静默生效。

### 6.4 配置生效（IdfProjectOpenConfigurator）

`ProjectManagerListener.projectOpened(Project)` 中执行，顺序固定：

1. `cfg = service.remove(project.getBasePath())`，为 null 直接返回。
2. 解析工具链：`ToolChainTool.findToolchainByEnvFile(cfg.envFile)`；找不到用 `newEnvToolChain` 重建（激活脚本仍在时）。
3. **预热 IDF 环境缓存**：`IdfEnvironmentService.setCache(toolchain, env)`，保证任务树/idf.py 立即有 env。环境读取可能弹 modal 进度，放后台异步，不阻塞 projectOpened。
4. **写 CMake profile**：
```java
CMakeSettings settings = CMakeSettings.getInstance(project);
List<Profile> profiles = settings.getProfiles();
Profile base = profiles.isEmpty() ? new Profile("idf") : profiles.get(0);
String opts = base.getGenerationOptions();
if (!cfg.targetFromConfig && !containsTargetFlag(opts)) {
    opts = appendFlag(opts, "-DIDF_TARGET=" + cfg.target); // 用 CMakeSettings.insertFlag/insertSubFlag，P0 校验格式
}
Profile idf = base.withName("idf")
        .withToolchainName(cfg.toolchainName)
        .withGenerationDir(new File(cfg.buildDir))
        .withGenerationOptions(opts);
settings.setProfiles(List.of(idf));
```
   注意 `withGenerationDir` 用**相对项目根**的 `File("build")`，与 `GeneratorActions` 一致。
5. `project.getService(IdfProjectConfigService.class).updateProfile("idf")`。
6. 若 CMake 已自动开始默认配置：`CMakeWorkspace ws = CMakeWorkspace.getInstance(project); ws.cancelActiveReload(); ws.scheduleReload()`；若尚未 link，则 `ws.linkCMakeProjectAsync(new File(project.getBasePath()))`。二者用 `ws.getModelProjectDir()/isRequiresInitialConfiguration()` 择一（P0 验证）。
7. 复用 `GeneratorActions.createDebugRunConfig()` 的逻辑创建默认调试配置（建议先抽到工具类，避免复制）。

**时序风险**（必须 P0 验证）：CMake workspace 初始化在 CLion 工作区管理里，`projectOpened` 是否一定早于首次 configure 需实测。若晚了，按优先顺序备选：
- A. 在 `openProjectAsync` 里用 `ProjectManagerEx.getInstanceEx().openProject(path, task)` 自行打开，在 `OpenProjectTaskBuilder.withBeforeOpenCallback(...)`（Java 友好的 `Predicate<Project>`）里写 profile；此时不尾调用，直接返回 Project；
- B. 打开前预写 `.idea/cmake.xml`（`CMakeSharedSettingsStorage` 确认存储文件名），让 CMake 插件自带配置加载；缺点是 XML schema 属内部格式；
- C. 只做"打开后配置 + 自动重载"，接受一次默认 configure（实现最稳，体验略差）。

### 6.5 向导 UI

复用现有控件风格（`GridPanel` + `i18nLabel`）：

```
工具链    [ IdfToolchainCombBox ▼ ]  [新建] [重建缓存]
Target    [ esp32s3 ▼ ]
Build目录 [ build            ]  [ ] 编辑
IDF Path  /path/to/esp-idf
IDF Tools /home/xxx/.espressif
```

- 工具链：直接 new `IdfToolchainCombBox`，默认选中 `IdfSysConfService.getLastChosenIdfToolchian()`（与 `IdfProjectSettingsStep.loadToolchain()` 一致）。首次加载会执行激活脚本，用 `ancestorAdded` 懒加载 + 现有缓存服务，避免打开即卡。
- Target：数据源 `$sys("idf.targets.last")`。可编辑性按配置来源决定（见 §6.7）：
  - `sdkconfig` 已含 `CONFIG_IDF_TARGET` → 选中该值并**禁用下拉框**（IDF 会对不一致直接 FATAL_ERROR，见 `targets.cmake:104-111`）；
  - 仅 `sdkconfig.defaults` 含 → 选中该值作为**推荐默认**，下拉框仍可编辑（改选时见 §6.7 的确认与改写规则）；
  - 两者都没有 → 默认 `esp32`，可编辑。
  禁用时在旁显示只读来源提示（`idf.open.project.target.from.sdkconfig`）。
- Build 目录：
```java
JTextField buildDirField = new JTextField("build");
buildDirField.setEnabled(false);
JCheckBox editable = new JCheckBox($i18n("idf.open.project.build.dir.edit"));
editable.addActionListener(e -> {
    buildDirField.setEnabled(editable.isSelected());
    if (editable.isSelected()) { buildDirField.requestFocusInWindow(); buildDirField.selectAll(); }
    else { buildDirField.setText("build"); } // 取消勾选回退默认值
});
```
  校验：非空、相对路径、不含 `..` 与路径分隔符；v1 **只允许单层目录名**（`[A-Za-z0-9._-]+`），见 §6.8。
- 对话框按钮：OK / Cancel；OK 在工具链加载完成前禁用。
- 建议把工具链选择区抽成 `IdfToolchainSelectorPanel`，同时替换新建向导重复代码（可选）。

### 6.6 sdkconfig / sdkconfig.defaults 解析

`IdfSdkconfigDefaults.resolve(Path projectDir)` → `{target, sourceFile, fromSdkconfig}`：

与 IDF 自身的猜测顺序对齐（`targets.cmake` 的 `__target_guess`：`SDKCONFIG` → 根 `sdkconfig` → `SDKCONFIG_DEFAULTS` → `sdkconfig.defaults`）：
1. 根 `sdkconfig` 中的 `CONFIG_IDF_TARGET` → `fromSdkconfig=true`（强约束；CMake cache 里 `SDKCONFIG` 指向其他文件的情况不处理）
2. `sdkconfig.defaults` 中的 `CONFIG_IDF_TARGET` → `fromSdkconfig=false`（推荐默认）
3. 都没有 → target=null，UI 用 `esp32`

`sdkconfig.defaults.<target>`（如 `sdkconfig.defaults.esp32s3`）**不参与推断**：它是 target 确定后才由 kconfgen 合并的附加配置，无法用来反推 target，v1 直接忽略。

正则（兼容两种写法）：
```java
Pattern.compile("^\\s*CONFIG_IDF_TARGET\\s*=\\s*\"?([A-Za-z0-9_]+)\"?\\s*$",
               Pattern.MULTILINE)
```
只匹配行首（允许缩进），忽略注释行；不解析 `CONFIG_IDF_TARGET_ESP32S3=y`（需 target→宏映射，v1 不做）。

列表校验：解析到的 target 若不在 `idf.targets.last` 中，动态加入下拉框并选中（兼容插件列表未收录的新芯片）。

### 6.7 Target 生效策略（已定）

IDF 的 target 解析顺序（`tools/cmake/targets.cmake` 的 `__target_init`/`__target_guess`）：
**CMake cache/env 的 `IDF_TARGET` > `SDKCONFIG` > 根 `sdkconfig` > defaults（`SDKCONFIG_DEFAULTS`/env 或 `sdkconfig.defaults`）> esp32**。
并且 `__target_init` 会拿 `IDF_TARGET` 与根 `sdkconfig` 中的 `CONFIG_IDF_TARGET` 比对，不一致直接 FATAL_ERROR。

按来源分别处理：

| 配置来源 | UI 行为 | 生效方式 |
|----------|---------|----------|
| `sdkconfig` 含 target | 选中并禁用 | 不传 `-DIDF_TARGET`，跟随 sdkconfig。若强行不同，configure 直接失败，所以禁用是必要的 |
| 仅 `sdkconfig.defaults` 含 target | 选中作为推荐默认，可编辑 | 未改选：不传 `-D`，IDF 从 defaults 猜得 target，一致 |
| 仅 `sdkconfig.defaults` 含 target，用户改选 | 弹确认："defaults 已固定 CONFIG_IDF_TARGET，继续将改写该文件" | 确认后把 `sdkconfig.defaults` 中该行改为新 target（保留其余行），仍不传 `-D`；拒绝则回退为文件中的值 |
| 两者都没有 | 默认 esp32，可编辑 | profile `generationOptions` 追加 `-DIDF_TARGET=<t>` |

为什么 defaults 场景不能直接 `-DIDF_TARGET`：`Kconfig` 中 `config IDF_TARGET` 的默认值来自环境变量 `$IDF_TARGET`，而 `sdkconfig.defaults` 里显式的 `CONFIG_IDF_TARGET=old` 会写进新生成的 sdkconfig；于是本次用新 target 编译、sdkconfig 记录旧 target，下次 configure 在 `targets.cmake:104-111` 报 FATAL_ERROR。`idf.py set-target` 也只重命名已有 sdkconfig（`project.cmake:107-112`），不会改 defaults，同样解决不了该冲突。

改写 defaults 属于"修改用户文件"，只在用户确认且确实改选时发生；改写前保留原文件内容（不新增注释），只替换 `^\s*CONFIG_IDF_TARGET\s*=.*$` 一行；文件中没有该行时追加到末尾。

### 6.7.1 `-DIDF_TARGET` 模式下 `set-target` 二次切换：set-target 成功后自动同步 profile

只有"根 `sdkconfig` 与 `sdkconfig.defaults` 都不含 target"时，才通过 profile 的 `generationOptions` 追加 `-DIDF_TARGET=<t>`。该参数会写入 CMake cache，并在**每次 configure** 时强制指定 target。

如果之后用 IDF 默认的 `idf.py set-target <new>` 做二次切换，会出现冲突：

- `sdkconfig` 中的 `CONFIG_IDF_TARGET` 被改为 `<new>`；
- profile 仍然传入旧的 `-DIDF_TARGET=<old>`；
- `tools/cmake/targets.cmake` 的 `__target_init` 会发现 `IDF_TARGET` 与根 `sdkconfig` 的 `CONFIG_IDF_TARGET` 不一致，直接 `FATAL_ERROR`，导致 CMake configure 失败。

v1 已通过自动同步消除该限制：状态栏切换 target 走的就是 `idf.py -B <buildDir> set-target <t>`，所以在该进程**退出码为 0** 后，在 EDT 上移除目标 profile 的 `-DIDF_TARGET`，再写回 `CMakeSettings`。此后 target 完全由 `sdkconfig` 决定，不再与 profile 冲突。

实现要点：

- 入口是 `CheckBuildTypeAction`（状态栏 target 切换），同步逻辑在 `EspIdfProjectUtil.removeProfileTargetFlag(project, profileName)`；
- 移除方式：`CMakeSettings.insertFlag(options, "-DIDF_TARGET", null)` 后再 `profile.withGenerationOptions(...)`，用 `settings.setProfiles(...)` 写回；profile 名取自当前选中 profile，找不到则取第一个；
- 只在退出码为 0 时同步，失败时保持 profile 原样，避免改坏用户设置；
- 只改选中 profile 的 generation options，不改写 `sdkconfig`/`sdkconfig.defaults`。

| 场景 | 二次切换行为 |
|------|--------------|
| target 由 `sdkconfig` 固定 | 不传 `-DIDF_TARGET`，`set-target` 正常生效 |
| target 由 `sdkconfig.defaults` 固定 | 不传 `-DIDF_TARGET`，`set-target` 正常生效 |
| 两者都没有，使用 `-DIDF_TARGET` | `set-target` 成功后插件自动移除 profile 的 `-DIDF_TARGET`，后续 configure 正常 |

遗留情况：在插件外（终端）执行 `idf.py set-target` 不会触发同步，profile 仍保留旧 `-DIDF_TARGET`；此时需手动删除该参数，或在状态栏重新切换一次 target。该冲突来自 CMake cache 中 `-DIDF_TARGET` 的优先级，不是本功能引入的新行为。

### 6.8 build 目录：v1 只支持单层

已定：v1 不允许子目录，输入校验为单层名字 `[A-Za-z0-9._-]+`。这样可绕开现有路径处理缺陷：
- `IdfProjectConfigComponent.java:109` `return generationDir.getName();`
- `EspIdfProjectUtil.java:98,103` 同样

它们只取目录名，遇到 `out/build` 会让任务树的 `-B` 指向 `build`（错误目录）。后续放开多级目录时，需一并改成相对项目根：
```java
Path base = Path.of(project.getBasePath());
String rel = base.relativize(generationDir.toPath()).toString();
```
失败（绝对路径/跨盘）时退回 `getPath()`。该修复本次不做。

### 6.9 plugin.xml / 资源变更

```xml
<extensions defaultExtensionNs="com.intellij">
  <projectOpenProcessor id="IdfCMakeProjectOpenProcessor"
      implementation="org.btik.espidf.project.open.IdfProjectOpenProcessor"
      order="first, before CMakeProjectOpenProcessor"/>
</extensions>
<applicationListeners>
  <listener class="org.btik.espidf.project.open.IdfProjectOpenConfigurator"
            topic="com.intellij.openapi.project.ProjectManagerListener"/>
</applicationListeners>
```

CMake 处理器自身声明为 `order="first"`，单独写 `before CMakeProjectOpenProcessor` 会与 `first` 形成排序环并抛 `SortingException`（`Could not satisfy sorting requirements`）。本处理器必须同时声明 `first`，再用 `before` 约束排到 CMake 前面；该组合已在 CLion 2026.3 的 `LoadingOrder` 上验证。

新 i18n key（`org_btik_espidf.properties` + `_zh_CN.properties`）：
`idf.open.project.title`、`idf.open.project.toolchain`、`idf.open.project.build.dir`、`idf.open.project.build.dir.edit`、`idf.open.project.target.from.sdkconfig`、`idf.open.project.target.conflict`、`idf.open.project.toolchain.not.ready`。

### 6.10 开关

`IdfOpenProjectSettings`（application 级 PersistenceStateComponent，或先挂在 `IdfSysConfManager` 的 json）提供 `interceptionEnabled`（默认 true）与 `askOnCommandLineOpen`（默认 false）。命令行/--wait 打开默认不弹窗，避免无人值守阻塞。

## 7. 跳过（需求 2）判定规则

满足任一即视为"已 CMake 配置过"，不弹窗：

1. `<root>/.idea/cmake.xml` 存在且包含 `<profile`；
2. `<root>/.idea/espidf_settings.xml` 存在且 `cmakeProfile` 非空（本插件已接管过）；
3. `<root>/build/CMakeCache.txt` 存在（默认 build 已 configure 过）；
4. 项目已在 `ProjectManager.getInstance().getOpenProjects()` 中（平台通常不会走到处理器，作为兜底）。

判定为纯文件存在性检查（v1 不解析 XML），避免依赖 CMake 存储 schema。

## 8. 边界与风险

| 编号 | 风险 | 影响 | 缓解 |
|------|------|------|------|
| R1 | EP order 是否真的压过 CMake 的 `first` | 拦截不生效，或打开时抛 `SortingException` | 已验证：CMake 为 `first`，单独 `before` 会形成排序环；注册为 `first, before CMakeProjectOpenProcessor` 可稳定排在其前（已用 2026.3 `LoadingOrder` 验证） |
| R2 | `projectOpened` 与 CMake 首次 configure 的先后 | 首次用默认 toolchain 配置 | P0 验证；备选 A/B/C 见 §6.4 |
| R3 | Java 实现 suspend 方法 | 打开卡死/异常 | 尾调用委托（§6.2），不改平台 continuation 语义 |
| R4 | 弹窗时机（非 EDT） | UI 异常 | `invokeAndWait` + dispatching 判断；CLI 不弹 |
| R5 | 工具链激活脚本执行慢 | 对话框卡顿 | 复用 `IdfToolchainCacheService` 缓存；懒加载；OK 在加载完成前禁用 |
| R6 | 非 IDF CMake 项目误判（BK7258/BEKEN） | 弹错窗 | 只认根 CMakeLists 的 IDF 特征；单测覆盖 BK 样例 |
| R7 | build 目录多级 | `-B` 错误 | v1 校验只允许单层目录名，见 §6.8 |
| R8 | `sdkconfig.defaults.*` 多 target | 预选错误 | 唯一才采用，否则 esp32 + 提示 |
| R9 | CMake 内部 API 升级 | 编译失败 | 集中到 `IdfCmakeBridge` |
| R10 | 只读/无权限目录、WSL/远程 | 写配置失败 | 打开前快速校验可写；失败降级为普通打开并通知 |
| R11 | 弹窗期间关闭 IDE/切换项目 | pending 配置残留 | 带时间戳，`projectOpened` 消费；超时清理 |
| R12 | `-DIDF_TARGET` 模式下 `set-target` 二次切换 | CMake configure FATAL_ERROR | v1 文档说明；切换 target 时同步更新/移除 profile 的 `-DIDF_TARGET`，或改用 sdkconfig/defaults 固定 target（见 §6.7.1） |

## 9. 实施步骤

### P0 验证（先做，决定最终方案）
1. 注册 EP，使用 `order="first, before CMakeProjectOpenProcessor"`（CMake 自身是 `first`，单独 `before` 会抛 `SortingException`），在 `canOpenProject` 打日志，验证打开 IDF 目录时先命中我们。
2. 实现"尾调用委托"，验证返回 `Project` 或 `COROUTINE_SUSPENDED` 均能正常打开项目。
3. 在 `projectOpened` 打时间戳，对比 CMake 首次 configure 开始时间；确认 profile 是否生效（看 `CMakeCache.txt` 的 `IDF_TARGET`）。
4. 验证 openProjectAsync 返回 null 的平台行为（仅为决定"取消"语义）。
5. 验证 `-DIDF_TARGET` 追加格式（`CMakeSettings.insertSubFlag` 输出）。

### P1 核心
1. `IdfProjectOpenDetector` + 单测（IDF / 非 IDF / 已配置）。
2. `IdfSdkconfigDefaults` + 单测（引号/无引号/注释/多 defaults/冲突）。
3. `IdfOpenProjectConfigService` + `IdfProjectOpenProcessor`（含开关、CLI 静默）。
4. `IdfOpenProjectDialog` + 面板（工具链、Target、build 复选框）。
5. `IdfProjectOpenConfigurator`（env cache + profile + updateProfile + reload/link）。
6. plugin.xml + i18n。

### P2 增强
1. target 冲突时打开后 `set-target`（复用 `CheckBuildTypeAction` 逻辑）。
2. 记住上次工具链/Target（已有 `LastChosenIdfToolchain`，Target 可加 `idf.target.last`）。
3. 抽取 `IdfToolchainSelectorPanel` 并替换新建向导重复代码。
4. 修复 `getCmakeBuildDir()/getBuildOutDir()` 的相对路径计算，放开多级 build 目录。
5. 欢迎页/File 菜单显式入口（Plan B 兜底）。

## 10. 验收用例

| # | 场景 | 期望 |
|---|------|------|
| 1 | 未配置 IDF 项目（无 .idea），仅 sdkconfig.defaults 含 `CONFIG_IDF_TARGET=esp32s3` | 弹窗；Target 预选 esp32s3 且**可编辑**；不改选时首次 configure 用 esp32s3，不改写任何文件 |
| 1b | 同上，用户改选 esp32c3 并确认 | 提示将改写 sdkconfig.defaults；确认后该行变为 esp32c3，其余行不变；不传 `-DIDF_TARGET`；configure 用 esp32c3 |
| 1c | 同上，用户在确认框点"否" | Target 回退为 esp32s3，不写文件 |
| 2 | 同上但无 target | Target 默认 esp32 且可编辑；`CMakeCache.txt` 含 `IDF_TARGET=esp32`（来自 `-DIDF_TARGET`） |
| 2b | 根 sdkconfig 含 `CONFIG_IDF_TARGET="esp32s3"` | Target 选中 esp32s3 且**下拉框禁用**，旁注来源；不传 `-D` |
| 3 | 已有 `.idea/cmake.xml` | 不弹窗，直接打开，profile 不变 |
| 4 | 已有 `build/CMakeCache.txt` | 不弹窗 |
| 5 | BK7258 CMake 工程 | 不弹窗，正常 CMake 流程 |
| 6 | 弹窗点 Cancel | 不写配置，按普通 CMake 打开；任务树按现有逻辑工作 |
| 7 | 勾选"编辑"把 build 改为 `out` | 任务树 `-B out`；`getCmakeBuildDir()==out` |
| 8 | 不勾选直接看 build 输入框 | 不可编辑，值为 build；勾选后才能输入 |
| 9 | 工具链未加载完点 OK | OK 禁用/提示 |
| 10 | 命令行打开同一目录 | 不弹窗，按普通 CMake 打开，不写配置 |
| 11 | 关闭弹窗后重开项目 | 第一次已写入 `.idea/cmake.xml`，第二次跳过 |

## 11. 已确认决策

1. **Cancel = 普通打开**：不登记配置、不中止打开，按 CLion 原生 CMake 流程打开项目（§6.2）。
2. **Target 可编辑性按来源定**（§6.7）：
   - 根 `sdkconfig` 已含 `CONFIG_IDF_TARGET` → 选中并禁用；
   - 仅 `sdkconfig.defaults` 含 → 选中作为推荐默认，可编辑；改选需确认并改写 defaults 中的该行；
   - 都不存在 → 默认 esp32，可编辑，通过 `-DIDF_TARGET` 生效。
3. **build 目录 v1 只支持单层名字**，默认 `build`，勾选"编辑"后才可改；子目录支持与路径修复留到后续（§6.8）。
4. 本功能只作用于 toolchain 版入口；idfenv 版向导保持现状。
5. **命令行 / `clion path` 打开不弹窗**：无人值守场景不能阻塞在弹窗上，按普通 CMake 流程直接打开、不写配置。此项为最终结论，不再保留"是否弹窗"的待定项。
6. **`-DIDF_TARGET` 模式不支持 `set-target` 二次切换**：该模式下 profile 固定 target，`set-target` 修改 sdkconfig 后，`targets.cmake` 的 target 一致性校验会失败并 `FATAL_ERROR`；v1 接受该限制并在文档中说明，后续可自动同步 profile（§6.7.1）。
