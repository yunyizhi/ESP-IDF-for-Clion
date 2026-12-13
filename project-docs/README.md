# 项目文档（内部）

本目录存放**非用户指导**类文档。面向插件使用者的说明手册在 [`docs/`](../docs/index.md)（VitePress 站点，发布到 GitHub Pages），两者不要混放。

## 目录约定

| 目录 | 内容 | 命名建议 |
|------|------|----------|
| [`design/`](design/) | 需求设计文档：需求拆解、可行性结论、方案取舍、实施步骤 | `<功能名>_design.md`，首行写明状态（设计稿/已实现）与目标版本 |
| [`mcp-cases/`](mcp-cases/) | MCP 用例：供 AI Agent 在其他机器上执行的回归/验收用例 | `<版本>-<主题>.md` |

## 现状

- `design/open_existing_idf_project.md` —— 打开已有 ESP-IDF CMake 项目的拦截与初始化向导实施文档（0.9.x）。
- `mcp-cases/0.9-custom-task-and-mcp.md` —— 0.9 回归测试用例：自定义任务 XML 与 MCP 工具。

## 新增文档时

1. 放对子目录，文件名用小写英文加连字符，版本号写在文件名前缀。
2. 用户可直接照着操作的步骤，写到 `docs/` 而不是这里。
