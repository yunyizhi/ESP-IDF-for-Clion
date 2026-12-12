package org.btik.espidf.project.generator.toolchain;

import com.intellij.execution.ExecutionException;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.text.StringUtil;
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
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import javax.swing.event.PopupMenuEvent;
import java.awt.*;
import java.io.IOException;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

import static com.jetbrains.cidr.cpp.toolchains.CPPToolSet.Kind.SYSTEM_UNIX_TOOLSET;
import static com.jetbrains.cidr.cpp.toolchains.CPPToolSet.Kind.SYSTEM_WINDOWS_TOOLSET;
import static org.btik.espidf.service.IdfEnvironmentService.IDF_PATH;
import static org.btik.espidf.util.EnvironmentVarUtil.getIdfVersion;
import static org.btik.espidf.util.I18nMessage.$i18n;
import static org.btik.espidf.util.I18nMessage.$i18nF;
import static org.btik.espidf.util.I18nMessage.NOTIFICATION_GROUP;
import static org.btik.espidf.util.ListCellRendererAttr.BLUE_ITALIC_SMALL_ATTRIBUTES;
import static org.btik.espidf.util.ListCellRendererAttr.GRAY_ITALIC_SMALL_ATTRIBUTES;
import static org.btik.espidf.util.OsUtil.IS_WINDOWS;

public class IdfToolchainCombBox extends ComboBox<IdfToolchain> {

    private static final HashMap<CPPToolchains.Toolchain, IdfToolchain> toolchainEnvMap = new HashMap<>();

    private static final HashSet<CPPToolchains.Toolchain> envFileNotIdfToolchains = new HashSet<>();

    private final Set<CPPToolchains.Toolchain> failedToolchainLoads = new HashSet<>();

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
        failedToolchainLoads.retainAll(envToolchains);
        toolchainEnvMap.forEach((toolchain, toolchainInfo) -> addItem(toolchainInfo));
    }

    public void reload() {
        toolchainEnvMap.clear();
        envFileNotIdfToolchains.clear();
        failedToolchainLoads.clear();
        load();
    }

    public void load() {
        final var toolSetKind = IS_WINDOWS ? SYSTEM_WINDOWS_TOOLSET : SYSTEM_UNIX_TOOLSET;
        List<CPPToolchains.Toolchain> envToolchains = ToolChainTool.getFilteredToolchains(
                (toolchain) -> (!toolchainEnvMap.containsKey(toolchain))
                        && (!envFileNotIdfToolchains.contains(toolchain))
                        && (!failedToolchainLoads.contains(toolchain))
                        && StringUtils.isNotEmpty(toolchain.getEnvironment())
                        && toolSetKind == toolchain.getToolSet().getKind()
        );
        StringJoiner errors = new StringJoiner("<br><br>");
        for (CPPToolchains.Toolchain envToolchain : envToolchains) {
            try {
                loadToolchain(envToolchain);
            } catch (IOException | ExecutionException e) {
                failedToolchainLoads.add(envToolchain);
                String title = $i18nF("esp.idf.read.envs.failed.toolchain", envToolchain.getName());
                String message = existingToolchainLoadErrorMessage(envToolchain.getEnvironment(), e);
                errors.add(StringUtil.escapeXmlEntities(title) + "<br>"
                        + StringUtil.escapeXmlEntities(message).replace("\n", "<br>"));
            }
        }
        syncMapToItems();
        String errorSummary = errors.toString();
        if (!errorSummary.isEmpty()) {
            String title = $i18n("esp.idf.read.envs.failed");
            NOTIFICATION_GROUP.createNotification(title, errorSummary, NotificationType.WARNING).notify(null);
        }
    }

    private IdfToolchain loadToolchain(CPPToolchains.Toolchain toolchain) throws IOException, ExecutionException {
        String envFile = toolchain.getEnvironment();
        String stamp = IdfToolchainCacheManager.requireScriptStamp(envFile);
        IdfToolchain loaded = toolchainEnvMap.get(toolchain);
        if (loaded != null && envFile.equals(loaded.getEnvFile()) && stamp.equals(loaded.getStamp())) {
            return loaded;
        }
        toolchainEnvMap.remove(toolchain);

        IdfToolchainCacheService cacheService = ApplicationManager.getApplication().getService(IdfToolchainCacheService.class);
        ModalTaskOwner owner = ModalTaskOwner.component(this);
        IdfToolchainCacheEntry entry = cacheService.get(envFile, stamp);
        if (entry == null) {
            entry = cacheService.buildAndCache(toolchain, owner);
        }

        Map<String, String> env = entry.getEnv();
        // 兼容历史缓存：部分非 IDF 工具链曾被误标为 idf。
        if (!entry.isIdf() || env == null || StringUtils.isEmpty(env.get(IDF_PATH))) {
            envFileNotIdfToolchains.add(toolchain);
            return null;
        }
        if (!entry.isHasSubVersion()) {
            entry.setIdfVersion(getIdfVersion(env, owner, toolchain.getName()), true);
            cacheService.put(entry);
        }
        return rememberToolchain(toolchain, entry);
    }

    private IdfToolchain rememberToolchain(CPPToolchains.Toolchain toolchain, IdfToolchainCacheEntry entry) {
        IdfToolchain idfToolchain = new IdfToolchain(toolchain, entry.getIdfVersion(),
                entry.getIdfPath(), entry.getIdfToolsPath(), entry.getEnv());
        idfToolchain.setAdfPath(entry.getAdfPath());
        idfToolchain.setEnvFile(entry.getEnvFile());
        idfToolchain.setStamp(entry.getStamp());
        envFileNotIdfToolchains.remove(toolchain);
        failedToolchainLoads.remove(toolchain);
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
        IdfToolchain idfToolchain;
        try {
            idfToolchain = loadToolchain(toolchain);
            failedToolchainLoads.remove(toolchain);
        } catch (IOException | ExecutionException e) {
            failedToolchainLoads.add(toolchain);
            String title = $i18nF("esp.idf.read.envs.failed.toolchain", toolchain.getName());
            showLoadError(existingToolchainLoadErrorMessage(toolchain.getEnvironment(), e), title);
            return;
        }
        if (idfToolchain == null) {
            showLoadError(
                    $i18nF("idf.is.not.esp.idf.tool.chain", toolchain.getEnvironment()),
                    $i18nF("idf.is.not.esp.idf.tool.chain.title", toolchain.getName()));
            return;
        }
        selectLoadedToolchain(idfToolchain);
    }

    void selectToolchain(CPPToolchains.Toolchain toolchain, IdfToolchainCacheEntry validatedEntry) {
        validatedEntry.setName(toolchain.getName());
        ApplicationManager.getApplication().getService(IdfToolchainCacheService.class).put(validatedEntry);
        selectLoadedToolchain(rememberToolchain(toolchain, validatedEntry));
    }

    private void selectLoadedToolchain(IdfToolchain idfToolchain) {
        syncMapToItems();
        setSelectedItem(idfToolchain);
    }

    private static String existingToolchainLoadErrorMessage(@Nullable String scriptPath, Exception error) {
        String key = error instanceof IdfToolchainCacheManager.ScriptFileException
                ? "idf.environment.script.toolchain.unreadable" : "idf.environment.script.toolchain.failed";
        return ToolChainTool.environmentLoadErrorMessage(scriptPath, error, key);
    }

    private void showLoadError(String message, String title) {
        ApplicationManager.getApplication().invokeLater(() -> {
            if (isShowing()) {
                Messages.showErrorDialog(this, message, title);
            }
        }, ModalityState.stateForComponent(this));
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
