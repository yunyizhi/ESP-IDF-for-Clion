package org.btik.espidf.project.generator.toolchain;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.platform.ide.progress.ModalTaskOwner;
import com.intellij.ui.PopupMenuListenerAdapter;
import com.intellij.ui.SimpleColoredComponent;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.util.ui.JBUI;
import com.jetbrains.cidr.cpp.toolchains.CPPToolchains;
import org.apache.commons.lang3.StringUtils;
import org.btik.espidf.conf.IdfToolchainCacheEntry;
import org.btik.espidf.conf.IdfToolchainCacheManager;
import org.btik.espidf.service.IdfToolchainCacheService;
import org.btik.espidf.ui.componets.DisabledEditor;
import org.btik.espidf.util.ToolChainTool;

import javax.swing.*;
import javax.swing.event.PopupMenuEvent;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

import static com.jetbrains.cidr.cpp.toolchains.CPPToolSet.Kind.SYSTEM_UNIX_TOOLSET;
import static com.jetbrains.cidr.cpp.toolchains.CPPToolSet.Kind.SYSTEM_WINDOWS_TOOLSET;
import static org.btik.espidf.service.IdfEnvironmentService.IDF_PATH;
import static org.btik.espidf.util.EnvironmentVarUtil.getIdfVersion;
import static org.btik.espidf.util.I18nMessage.$i18nF;
import static org.btik.espidf.util.ListCellRendererAttr.BLUE_ITALIC_SMALL_ATTRIBUTES;
import static org.btik.espidf.util.ListCellRendererAttr.GRAY_ITALIC_SMALL_ATTRIBUTES;
import static org.btik.espidf.util.OsUtil.IS_WINDOWS;

public class IdfToolchainCombBox extends ComboBox<IdfToolchain> {

    private static final HashMap<CPPToolchains.Toolchain, IdfToolchain> toolchainEnvMap = new HashMap<>();

    private static final HashSet<CPPToolchains.Toolchain> envFileNotIdfToolchains = new HashSet<>();

    public IdfToolchainCombBox() {
        setRenderer(new IdfToolchainListCellRenderer());
        setEditable(true);
        setEditor(new DisabledEditor());
        setLightWeightPopupEnabled(true);
        addPopupMenuListener(new PopupMenuListenerAdapter() {

            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent event) {
                Object selectedItem = getSelectedItem();
                IdfToolchain lastSelectedItem = null;
                if (selectedItem instanceof IdfToolchain oldSelected) {
                    lastSelectedItem = oldSelected;
                }
                load();
                if (lastSelectedItem != null) {
                    setSelectedItem(lastSelectedItem);
                }
            }
        });

    }

    private void syncMapToItems() {
        removeAllItems();
        final var toolSetKind = IS_WINDOWS ? SYSTEM_WINDOWS_TOOLSET : SYSTEM_UNIX_TOOLSET;
        Set<CPPToolchains.Toolchain> envToolchains = ToolChainTool.getFilteredToolchains(
                (toolchain) ->
                        StringUtils.isNotEmpty(toolchain.getEnvironment())
                                && toolSetKind == toolchain.getToolSet().getKind(),
                Collectors.toSet()
        );
        toolchainEnvMap.keySet().removeIf(toolchain -> !envToolchains.contains(toolchain));
        toolchainEnvMap.forEach((toolchain, toolchainInfo) -> addItem(toolchainInfo));
    }

    public void reload() {
        toolchainEnvMap.clear();
        envFileNotIdfToolchains.clear();
        load();
    }

    public void load() {
        final var toolSetKind = IS_WINDOWS ? SYSTEM_WINDOWS_TOOLSET : SYSTEM_UNIX_TOOLSET;
        List<CPPToolchains.Toolchain> envToolchains = ToolChainTool.getFilteredToolchains(
                (toolchain) -> (!toolchainEnvMap.containsKey(toolchain))
                        && (!envFileNotIdfToolchains.contains(toolchain))
                        && StringUtils.isNotEmpty(toolchain.getEnvironment())
                        && toolSetKind == toolchain.getToolSet().getKind()
        );
        for (CPPToolchains.Toolchain envToolchain : envToolchains) {
            loadToolchain(envToolchain);
        }
        syncMapToItems();
    }

    private IdfToolchain loadToolchain(CPPToolchains.Toolchain toolchain) {
        if (toolchainEnvMap.containsKey(toolchain)) {
            return toolchainEnvMap.get(toolchain);
        }
        // 先尝试插件级持久化缓存：命中且激活脚本未变化则直接复用，避免执行脚本与读取版本
        String envFile = toolchain.getEnvironment();
        String stamp = IdfToolchainCacheManager.computeStamp(envFile);
        IdfToolchainCacheService cacheService = ApplicationManager.getApplication().getService(IdfToolchainCacheService.class);
        // stamp 为 null 表示无法校验新鲜度（脚本缺失/异常），此时不使用缓存，强制走实读
        boolean cacheable = stamp != null;
        if (cacheable) {
            IdfToolchainCacheEntry cached = cacheService.get(envFile, stamp);
            if (cached != null) {
                if (!cached.isIdf()) {
                    envFileNotIdfToolchains.add(toolchain);
                    return null;
                }
                Map<String, String> cachedEnv = cached.getEnv() == null ? new HashMap<>() : cached.getEnv();
                // 兼容历史缓存：非 IDF 工具链曾被误标为 idf，缺少 IDF_PATH 时按非 IDF 处理
                if (StringUtils.isEmpty(cachedEnv.get(IDF_PATH))) {
                    envFileNotIdfToolchains.add(toolchain);
                    return null;
                }
                IdfToolchain idfToolchain = new IdfToolchain(toolchain, cached.getIdfVersion(),
                        cached.getIdfPath(), cached.getIdfToolsPath(), cachedEnv);
                idfToolchain.setAdfPath(cached.getAdfPath());
                if (!cached.isHasSubVersion()) {
                    String version = getIdfVersion(cachedEnv, ModalTaskOwner.component(this), toolchain.getName());
                    idfToolchain.setIdfVersion(version);
                    cached.setIdfVersion(version, true);
                    cacheService.put(cached);
                }
                toolchainEnvMap.put(toolchain, idfToolchain);
                return idfToolchain;
            }
        }

        // 缓存未命中：交由缓存管理器读取激活脚本并构建/写入缓存
        IdfToolchainCacheEntry built = cacheService.buildAndCache(toolchain, ModalTaskOwner.component(this));
        if (built == null) {
            return null;
        }
        if (!built.isIdf()) {
            envFileNotIdfToolchains.add(toolchain);
            return null;
        }
        IdfToolchain idfToolchain = new IdfToolchain(toolchain, built.getIdfVersion(),
                built.getIdfPath(), built.getIdfToolsPath(),
                built.getEnv() == null ? new HashMap<>() : built.getEnv());
        idfToolchain.setAdfPath(built.getAdfPath());
        toolchainEnvMap.put(toolchain, idfToolchain);
        return idfToolchain;
    }

    public void setSelectedToolchain(String lastEnvFile) {
        CPPToolchains.Toolchain toolChain = ToolChainTool.findToolchainByEnvFile(lastEnvFile);
        selectToolchain(toolChain);
    }

    public void selectToolchain(CPPToolchains.Toolchain toolchain) {
        if (toolchain == null) {
            return;
        }
        IdfToolchain idfToolchain = loadToolchain(toolchain);
        if (idfToolchain == null) {
            JOptionPane.showMessageDialog(this,
                    $i18nF("idf.is.not.esp.idf.tool.chain", toolchain.getEnvironment()),
                    $i18nF("idf.is.not.esp.idf.tool.chain.title", toolchain.getName()),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        syncMapToItems();
        setSelectedItem(idfToolchain);
    }

    public static class IdfToolchainListCellRenderer implements ListCellRenderer<IdfToolchain> {

        @Override
        public Component getListCellRendererComponent(JList<? extends IdfToolchain> list, IdfToolchain idfInfo, int index, boolean isSelected, boolean cellHasFocus) {
            if (idfInfo == null) {
                return new JPanel(new BorderLayout());
            }
            JPanel panel = new JPanel(new BorderLayout());
            panel.getAccessibleContext().setAccessibleName(idfInfo.getName());
            panel.setOpaque(true);
            panel.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));

            Color bg = isSelected ? list.getSelectionBackground() : list.getBackground();
            panel.setBackground(bg);

            SimpleColoredComponent primary = new SimpleColoredComponent();
            primary.setOpaque(false); // 透明背景，继承 panel 背景
            primary.setIpad(JBUI.emptyInsets());
            primary.append(idfInfo.getName(), SimpleTextAttributes.REGULAR_ATTRIBUTES);
            primary.append(" ", SimpleTextAttributes.REGULAR_ATTRIBUTES);
            primary.append(idfInfo.getIdfVersion(), BLUE_ITALIC_SMALL_ATTRIBUTES);
            SimpleColoredComponent secondary = new SimpleColoredComponent();
            secondary.setOpaque(false);
            secondary.setIpad(JBUI.emptyInsets()); // 更小内边距
            String path = idfInfo.getAdfPath(); // 优先展示 ADF 路径
            if (StringUtils.isEmpty(path)) {
                path = idfInfo.getIdfPath();
            }
            secondary.append(path, GRAY_ITALIC_SMALL_ATTRIBUTES);
            JPanel textPanel = new JPanel();
            textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
            textPanel.setOpaque(false);
            textPanel.add(primary);
            textPanel.add(secondary);

            panel.add(textPanel, BorderLayout.CENTER);
            return panel;
        }
    }
}
