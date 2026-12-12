---
layout: home

hero:
  name: ESP-IDF for CLion
  text: 非官方的 ESP-IDF CLion 插件
  tagline: 新建项目向导 · 快捷命令树 · 调试 · Menuconfig GUI · 固件占用分析 · MCP 工具
  actions:
    - theme: brand
      text: 新建项目
      link: /new-project/windows
    - theme: alt
      text: 功能总览
      link: /task-tree

features:
  - title: 新建项目向导
    details: 选择 EIM 安装的 ESP-IDF 或源码目录，自动生成 Toolchain 与 CMake Profile。
  - title: 快捷命令树
    details: 把常用 idf.py 命令与自定义任务挂到任务树，双击即可运行。
  - title: 调试
    details: 集成 openocd/gdb，支持断点、线程、变量、内存视图与外设寄存器。
  - title: Menuconfig GUI
    details: 图形化 Kconfig 树，通过 confserver 实时修改 sdkconfig。
---

::: tip 版本说明
当前文档对应插件版本 **0.9**，对应 CLion **263**（2026.3 正式版）。若无法升级到该 CLion 版本，请先升级 CLion 后再尝试。
:::

这是一个非官方的 ESP-IDF CLion 插件。CLion 官方文档中也介绍了[不用插件的 ESP-IDF 配置方式](https://www.jetbrains.com/help/clion/esp-idf.html)。

> 插件依赖 Toolchain 添加 export 环境变量脚本的能力：执行 cmake 时，从 Toolchain 环境变量脚本中读出的环境变量可被 ESP-IDF 项目使用，从而正常加载 cmake；
> 同时可以完全基于 cmake，运行对应的 cmake target 来开发 ESP32。
>
> 本插件同样基于 CLion 的 Toolchain 环境变量脚本配置，来自动配置 ESP-IDF 项目。

## 插件安装

* 在 CLion 插件市场搜索 `ESP-IDF`

  ![market_place.png](/images/market_place.png)

* 访问 [ESP-IDF](https://plugins.jetbrains.com/plugin/23886-esp-idf/) 查看全部版本

* 也可以在 [release](https://github.com/yunyizhi/ESP-IDF-for-Clion/releases) 仓库下载最新版本后离线安装

![install_from_disk.png](/images/install_from_disk.png)

release 仓库会出现预览版，插件市场一般需要两个工作日审核，正式版也会比插件市场更早。

## 项目创建向导

本插件在 CLion 新建项目选项中添加 ESP-IDF 选项。

![newProject.png](/images/newProject.png)

允许多个 ESP-IDF 共存。

> 多个 ESP-IDF 共存的前提是多个 ESP-IDF 本身不会冲突，请保证每个 ESP-IDF 的命令行可用，才能被选择用于新建项目。

### 调试

0.4 新增调试功能：可以断点调试，查看线程、变量，集成 gdb 控制台、内存视图和外设寄存器查看。

![debug.png](/images/debug.png)

## 快捷命令树

本插件封装了一些常用 ESP-IDF 命令，详见[快捷命令树](/task-tree)。

![task_tree.png](/images/task_tree.png)

## 项目设置

支持单项目配置，详见[设置](/settings)。

![settings.png](/images/settings.png)

## Menuconfig GUI

0.6 新增，对 Menuconfig 做了图形封装，详见 [Menuconfig 的 GUI](/config-ui)。

![kconf_ui_base.png](/images/kconf_ui_base.png)
