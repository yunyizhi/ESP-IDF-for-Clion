import { defineConfig } from 'vitepress'

// GitHub Pages 项目站点的路径前缀；本地预览可用 VITEPRESS_BASE 覆盖。
const base = process.env.VITEPRESS_BASE || '/ESP-IDF-for-Clion/'

export default defineConfig({
  base,
  lang: 'zh-CN',
  title: 'ESP-IDF for CLion',
  description: 'ESP-IDF for CLion 插件用户指导手册',
  cleanUrls: true,
  // 默认深色主题，访问者仍可手动切回浅色。
  appearance: 'dark',
  themeConfig: {
    nav: [
      { text: '新建项目', link: '/new-project/windows' },
      { text: '任务树', link: '/task-tree' },
      { text: '调试', link: '/debug' },
      { text: 'MCP 工具', link: '/mcp' },
      { text: '插件市场', link: 'https://plugins.jetbrains.com/plugin/23886-esp-idf/' }
    ],
    sidebar: [
      { text: '简介', link: '/' },
      {
        text: '新建项目',
        collapsed: false,
        items: [
          { text: 'Windows', link: '/new-project/windows' },
          { text: 'Linux', link: '/new-project/linux' },
          { text: 'macOS', link: '/new-project/macos' },
          { text: '旧版（0.7 及以前）', link: '/new-project/legacy' }
        ]
      },
      {
        text: '快捷命令树',
        collapsed: false,
        items: [
          { text: '总览', link: '/task-tree' },
          { text: '自定义任务', link: '/custom-task' },
          { text: '固件占用分析', link: '/size-analysis' }
        ]
      },
      { text: '设置', link: '/settings' },
      { text: 'Menuconfig 的 GUI', link: '/config-ui' },
      { text: '打开 IDF 项目', link: '/open-idf-project' },
      { text: 'Debug', link: '/debug' },
      { text: 'Profile', link: '/profiles' },
      { text: 'Toolchain', link: '/toolchain' },
      { text: 'ADF', link: '/adf' },
      { text: 'MCP 工具', link: '/mcp' }
    ],
    search: { provider: 'local' },
    outline: { level: [2, 3], label: '本页目录' },
    docFooter: { prev: '上一篇', next: '下一篇' },
    lastUpdated: { text: '最后更新' },
    socialLinks: [
      { icon: 'github', link: 'https://github.com/yunyizhi/ESP-IDF-for-Clion' }
    ]
  }
})
