# 文档更新操作记录（VitePress → GitHub Pages）

本文记录「改文档 → 本地预览 → 提交 → CI 发布」这条链路怎么走，供以后照做。
用户指导手册由 **VitePress** 构建，源码单语（简体中文），站点产物由 GitHub Actions 发布到 GitHub Pages，**不再入库**。

---

## 一、目录与文件

| 路径 | 作用 | 是否随版本控制 |
|------|------|----------------|
| `../docs/*.md`、`../docs/new-project/*.md` | 文档正文（唯一需要手写的地方） | 是 |
| `../docs/.vitepress/config.mts` | 站点配置：导航、侧边栏、搜索、base 路径 | 是 |
| `../docs/public/images` | 文档图片，按 `/images/xxx.png` 引用 | 是 |
| `../docs/public/esp-tasks*.xsd` | 自定义任务 XSD，需以站点根路径对外提供（`.../esp-tasks-v0.9.xsd`） | 是 |
| `../docs/package.json`、`package-lock.json` | npm 项目定义，CI 用 `npm ci` | 是 |
| `../docs/node_modules`、`../docs/.vitepress/dist`、`../docs/.vitepress/cache` | 依赖与构建产物 | 否（已 gitignore） |
| `../.github/workflows/deploy-docs.yml` | 构建并发布到 GitHub Pages 的 CI | 是 |

> 站点根路径由 `base` 决定，默认 `/ESP-IDF-for-Clion/`（GitHub Pages 项目站点的仓库名），可用环境变量 `VITEPRESS_BASE` 覆盖；本地预览不需要改。

---

## 二、操作步骤

### 1. 本地预览

```bash
cd docs
npm install          # 首次
npm run dev          # http://localhost:5173/ESP-IDF-for-Clion/
```

也可以用 Gradle 任务：`./gradlew docsDev`（另有 `docsInstall`、`docsBuild`）。

### 2. 校验构建

```bash
cd docs
npm run build                       # 产物在 docs/.vitepress/dist
```

构建会做**死链检查**：站内链接写错（例如 `](/不存在的页)`）会直接失败，按提示修正即可。
站外链接不检查。

### 3. 校验产物

```bash
grep -c "outputAvailable" dist/mcp.html    # 关键字应出现
ls dist/images | head                      # 图片已拷入 public
ls dist/*.xsd                              # XSD 在站点根
```

### 4. 提交

```bash
git add -- docs   # 只提交源文件
git commit -m "docs: 更新 xxx 文档" -m "说明本次改了什么"
git push
```

推送到 `dev`（或 `main`）且改动命中 `docs/**` 时，`.github/workflows/deploy-docs.yml` 会构建并发布到 Pages。
也可在 Actions 页面手动 `workflow_dispatch`。

**不要提交**这些（生成物或依赖）：

| 路径 | 原因 |
|------|------|
| `docs/node_modules/` | npm 依赖 |
| `docs/.vitepress/dist/` | 站点产物，CI 构建 |
| `docs/.vitepress/cache/` | Vite 缓存 |
| `.idea/`、`.intellijPlatform/` | IDE / IntelliJ Platform 缓存 |

---

## 三、常见问题

1. **只改了 md，GitHub Pages 为什么没变？**
   站点只在 Actions 构建成功后更新；确认提交已推送到默认分支 `dev`（或 `main`），并查看 `Deploy docs to GitHub Pages` 工作流是否成功。

2. **页面没有样式、图片全部 404、`:::` 原样显示？**
   说明 Pages 仍然用「Deploy from a branch」发布：GitHub 让 Jekyll 直接把 `docs/` 里的 Markdown 渲染成页面，VitePress 的 CSS 与 `base` 前缀都不会生效（页面 HTML 里能看到 `generator: Jekyll`）。
   到仓库 Settings → Pages → Build and deployment → Source 选择 **GitHub Actions**，再重跑工作流即可，该设置只需改一次。

3. **新增一篇页面**
   在 `docs/` 下新建 md，并在 `docs/.vitepress/config.mts` 的 `themeConfig.sidebar` 里加入条目，否则页面能访问但不会出现在侧边栏。

4. **图片放哪、怎么引用**
   放到 `docs/public/images/`，正文写 `![说明](/images/xxx.png)`；构建时会自动加上 `base` 前缀。文件名避免空格与中文。

5. **页面上的自定义锚点**
   VitePress 用 `### 标题 {#anchor}` 语法（原 Writerside 的 `{id="anchor"}` 已全部转换）。

6. **多命令示例怎么排版**
   同一段命令的多种写法用 VitePress 的 `::: code-group` 代码分组（原 Writerside `<tabs>`），例如：

   ```md
   ::: code-group

   ```bash [直接安装]
   ./install.sh
   ```

   ```bash [使用中国站]
   export PIP_INDEX_URL=https://mirrors.aliyun.com/pypi/simple/
   ./install.sh
   ```

   :::
   ```

7. **构建可以离线跑吗？**
   不能。`npm install` / `npm ci` 需要网络（首次安装依赖、CI 拉取依赖均走 npm registry）。

---

## 四、从 Writerside 迁移的对应关系

| 原（Writerside） | 现（VitePress） |
|------|------|
| `doc_source/topics/zh/home.md` | `docs/index.md` |
| `doc_source/topics/zh/new_porject/*.md` | `docs/new-project/*.md` |
| `doc_source/topics/zh/toolTree.md` | `docs/task-tree.md` |
| `doc_source/topics/zh/customTask.md` | `docs/custom-task.md` |
| `doc_source/topics/zh/size_analysis.md` | `docs/size-analysis.md` |
| `doc_source/topics/zh/configUi.md` | `docs/config-ui.md` |
| `doc_source/topics/zh/openIdfProject.md` | `docs/open-idf-project.md` |
| 其余 `camelCase.md` | 同名 `kebab-case.md` |
| `espidf.tree`（目录树） | `docs/.vitepress/config.mts` 的 `sidebar` |
| `doc_source/images` | `docs/public/images` |
| `docs/esp-tasks*.xsd` | `docs/public/esp-tasks*.xsd` |
| `<tabs>/<tab>`、`<code-block>` | `::: code-group` 或小节标题 |
| `{id="x"}` | `{#x}` |
| `docs/*.html`（提交的静态产物） | 不再入库，CI 构建 |
