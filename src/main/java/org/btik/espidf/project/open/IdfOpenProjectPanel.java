package org.btik.espidf.project.open;

import com.intellij.notification.NotificationType;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.ui.VerticalFlowLayout;
import com.intellij.platform.ide.progress.ModalTaskOwner;
import com.intellij.ui.AncestorListenerAdapter;
import com.intellij.ui.components.JBPanel;
import com.jetbrains.cidr.cpp.toolchains.CPPToolchains;
import org.apache.commons.lang3.StringUtils;
import org.btik.espidf.conf.LastChosenIdfToolchain;
import org.btik.espidf.project.generator.toolchain.CustomScriptDialog;
import org.btik.espidf.project.generator.toolchain.EimDialog;
import org.btik.espidf.project.generator.toolchain.IdfToolchain;
import org.btik.espidf.project.generator.toolchain.IdfToolchainCombBox;
import org.btik.espidf.service.IdfSysConfService;
import org.btik.espidf.service.IdfToolchainCacheService;
import org.btik.espidf.ui.componets.GridPanel;
import org.btik.espidf.util.ToolChainTool;
import org.btik.espidf.util.UIUtils;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import javax.swing.event.AncestorEvent;
import java.awt.*;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.btik.espidf.service.IdfEnvironmentService.DEFAULT_IDF_TOOLS_PATH;
import static org.btik.espidf.util.I18nMessage.$i18n;
import static org.btik.espidf.util.I18nMessage.$i18nF;
import static org.btik.espidf.util.I18nMessage.NOTIFICATION_GROUP;
import static org.btik.espidf.util.SysConf.$sys;

/**
 * 打开已有 ESP-IDF 项目时的表单：工具链、Target、build 目录。
 */
public class IdfOpenProjectPanel extends JBPanel<IdfOpenProjectPanel> {

    private static final Pattern BUILD_DIR_NAME = Pattern.compile("[A-Za-z0-9._-]+");

    private final Path projectDir;
    private IdfSdkconfigDefaults.ResolvedTarget resolvedTarget;

    private final IdfToolchainCombBox toolchainBox = new IdfToolchainCombBox();
    private final ComboBox<String> targetBox = new ComboBox<>();
    private final JTextField buildDirField = new JTextField(IdfOpenProjectConfig.DEFAULT_BUILD_DIR, 20);
    private final JCheckBox editableBuildDir = new JCheckBox($i18n("idf.open.project.build.dir.edit"));
    private final JLabel idfPathLabel = new JLabel();
    private final JLabel idfToolsPathLabel = new JLabel();
    private final JLabel targetSourceLabel = new JLabel();

    private final Runnable onToolchainReady;

    private boolean toolchainLoaded;
    private boolean toolchainReady;
    private boolean toolchainLoadFinished;
    private boolean suppressTargetEvent;

    public IdfOpenProjectPanel(Path projectDir,
                               IdfSdkconfigDefaults.ResolvedTarget resolvedTarget,
                               Runnable onToolchainReady) {
        super(new VerticalFlowLayout(0, 2));
        this.projectDir = projectDir;
        this.resolvedTarget = resolvedTarget;
        this.onToolchainReady = onToolchainReady;

        GridPanel gridPanel = new GridPanel(5, 2);
        gridPanel.addNewFormRow("idf.open.project.toolchain", createToolchainPanel(), true);
        gridPanel.addNewFormRow("idf.open.project.target", createTargetPanel(), true);
        gridPanel.addNewFormRow("idf.open.project.build.dir", createBuildDirPanel(), true);
        gridPanel.addNewFormRow("idf.open.project.idf.path", idfPathLabel, true);
        gridPanel.addNewFormRow("idf.open.project.idf.tools.path", idfToolsPathLabel, true);
        add(gridPanel, BorderLayout.WEST);

        addAncestorListener(new AncestorListenerAdapter() {
            @Override
            public void ancestorAdded(AncestorEvent event) {
                if (!toolchainLoaded) {
                    ApplicationManager.getApplication().invokeLater(IdfOpenProjectPanel.this::loadToolchain);
                }
            }
        });
    }

    private JPanel createToolchainPanel() {
        JPanel toolchainPanel = new JPanel(new GridLayout(1, 3, 4, 0));
        UIUtils.setWidth(toolchainBox, 250);
        toolchainBox.addItemListener(event -> {
            Object item = toolchainBox.getSelectedItem();
            if (item instanceof IdfToolchain idfToolchain) {
                updateToolchainLabels(idfToolchain);
                toolchainReady = true;
            }
            if (onToolchainReady != null) {
                onToolchainReady.run();
            }
        });

        JButton newToolchainButton = new JButton($i18n("idf.common.new"));
        newToolchainButton.setToolTipText($i18n("idf.toolchain.new"));
        JPopupMenu newToolchainMenu = new JPopupMenu();
        JMenuItem byEim = new JMenuItem($i18n("idf.env.type.tool.chian.eim"));
        byEim.addActionListener(e -> openEimDialog());
        JMenuItem byScript = new JMenuItem($i18n("idf.env.type.tool.chian.custom.script"));
        byScript.addActionListener(e -> openCustomScriptDialog());
        newToolchainMenu.add(byEim);
        newToolchainMenu.add(byScript);
        newToolchainButton.addActionListener(e ->
                newToolchainMenu.show(newToolchainButton, 0, newToolchainButton.getHeight()));

        JButton rebuildCacheButton = new JButton();
        rebuildCacheButton.setIcon(com.intellij.icons.AllIcons.Actions.Rebuild);
        rebuildCacheButton.setToolTipText($i18n("idf.toolchain.cache.rebuild.tip"));
        rebuildCacheButton.addActionListener(e -> rebuildToolchainCache());

        toolchainPanel.add(toolchainBox);
        toolchainPanel.add(newToolchainButton);
        toolchainPanel.add(rebuildCacheButton);
        return toolchainPanel;
    }

    private JPanel createTargetPanel() {
        String targets = $sys("idf.targets.last");
        for (String target : targets.trim().split(",")) {
            if (StringUtils.isNotEmpty(target)) {
                targetBox.addItem(target);
            }
        }
        UIUtils.setWidth(targetBox, 160);
        String selected = resolvedTarget.found() ? resolvedTarget.target() : "esp32";
        if (!containsTarget(selected)) {
            targetBox.addItem(selected);
        }
        targetBox.setSelectedItem(selected);
        targetBox.setEnabled(!resolvedTarget.fromSdkconfig());
        updateTargetSourceLabel();

        targetBox.addItemListener(event -> {
            if (event.getStateChange() != java.awt.event.ItemEvent.SELECTED || suppressTargetEvent) {
                return;
            }
            onTargetChanged(String.valueOf(event.getItem()));
        });

        JPanel targetPanel = new JPanel(new BorderLayout(6, 0));
        targetPanel.add(targetBox, BorderLayout.WEST);
        targetPanel.add(targetSourceLabel, BorderLayout.CENTER);
        return targetPanel;
    }

    private JPanel createBuildDirPanel() {
        buildDirField.setEnabled(false);
        editableBuildDir.addActionListener(e -> {
            boolean editable = editableBuildDir.isSelected();
            buildDirField.setEnabled(editable);
            if (editable) {
                buildDirField.requestFocusInWindow();
                buildDirField.selectAll();
            } else {
                buildDirField.setText(IdfOpenProjectConfig.DEFAULT_BUILD_DIR);
            }
            if (onToolchainReady != null) {
                onToolchainReady.run();
            }
        });

        JPanel buildPanel = new JPanel(new BorderLayout(6, 0));
        buildPanel.add(buildDirField, BorderLayout.CENTER);
        buildPanel.add(editableBuildDir, BorderLayout.EAST);
        return buildPanel;
    }

    private boolean containsTarget(String target) {
        for (int i = 0; i < targetBox.getItemCount(); i++) {
            if (target.equals(targetBox.getItemAt(i))) {
                return true;
            }
        }
        return false;
    }

    private void updateTargetSourceLabel() {
        if (resolvedTarget.fromSdkconfig()) {
            targetSourceLabel.setText($i18n("idf.open.project.target.from.sdkconfig"));
        } else if (resolvedTarget.fromDefaults()) {
            targetSourceLabel.setText($i18n("idf.open.project.target.from.defaults"));
        } else {
            targetSourceLabel.setText("");
        }
    }

    private void onTargetChanged(String newTarget) {
        if (!resolvedTarget.fromDefaults() || newTarget.equals(resolvedTarget.target())) {
            return;
        }
        int answer = Messages.showYesNoDialog(this,
                $i18nF("idf.open.project.target.conflict", resolvedTarget.target(), newTarget),
                $i18n("idf.open.project.target.conflict.title"),
                Messages.getQuestionIcon());
        if (answer != Messages.YES) {
            revertTarget();
            return;
        }
        try {
            IdfSdkconfigDefaults.rewriteTarget(resolvedTarget.source(), newTarget);
            resolvedTarget = new IdfSdkconfigDefaults.ResolvedTarget(
                    newTarget, resolvedTarget.source(), false);
            updateTargetSourceLabel();
        } catch (Exception e) {
            Messages.showErrorDialog(this,
                    $i18nF("idf.open.project.target.rewrite.failed", String.valueOf(e.getMessage())),
                    $i18n("idf.open.project.title"));
            revertTarget();
        }
    }

    private void revertTarget() {
        suppressTargetEvent = true;
        targetBox.setSelectedItem(resolvedTarget.target());
        suppressTargetEvent = false;
    }

    public void loadToolchain() {
        if (toolchainLoaded) {
            return;
        }
        toolchainLoaded = true;
        try {
            IdfSysConfService service = ApplicationManager.getApplication().getService(IdfSysConfService.class);
            LastChosenIdfToolchain lastChosen = service.getLastChosenIdfToolchian();
            boolean selected = false;
            if (lastChosen != null && StringUtils.isNotEmpty(lastChosen.getEnvFile())) {
                toolchainBox.setSelectedToolchain(lastChosen.getEnvFile());
                selected = toolchainBox.getSelectedItem() instanceof IdfToolchain;
            }
            if (!selected) {
                toolchainBox.load();
                if (toolchainBox.getItemCount() > 0) {
                    toolchainBox.setSelectedIndex(0);
                }
            }
        } catch (Exception e) {
            toolchainReady = false;
        }
        Object selectedItem = toolchainBox.getSelectedItem();
        if (selectedItem instanceof IdfToolchain idfToolchain) {
            toolchainReady = true;
            updateToolchainLabels(idfToolchain);
        }
        toolchainLoadFinished = true;
        if (onToolchainReady != null) {
            onToolchainReady.run();
        }
    }

    private void updateToolchainLabels(IdfToolchain idfToolchain) {
        idfPathLabel.setText(StringUtils.defaultString(idfToolchain.getIdfPath()));
        String toolsPath = idfToolchain.getIdfToolsPath();
        if (StringUtils.isEmpty(toolsPath)) {
            toolsPath = $i18n("idf.tools.path.not.set.default") + ' ' + DEFAULT_IDF_TOOLS_PATH;
        }
        idfToolsPathLabel.setText(toolsPath);
    }

    private void openEimDialog() {
        EimDialog dialog = new EimDialog(this, $i18n("idf.create.toolchain.by.eim"));
        dialog.show();
        if (dialog.getExitCode() != EimDialog.OK_EXIT_CODE) {
            return;
        }
        selectNewToolchain(dialog.getScriptPath(), dialog.getToolChainName());
    }

    private void openCustomScriptDialog() {
        CustomScriptDialog dialog = new CustomScriptDialog(this, $i18n("idf.create.toolchain.by.custom.script"));
        dialog.show();
        if (dialog.getExitCode() != CustomScriptDialog.OK_EXIT_CODE) {
            return;
        }
        selectNewToolchain(dialog.getScriptPath(), dialog.getToolChainName());
    }

    private void selectNewToolchain(String scriptPath, String name) {
        CPPToolchains.Toolchain toolchain = ToolChainTool.newEnvToolChain(scriptPath, name);
        toolchainBox.selectToolchain(toolchain);
    }

    private void rebuildToolchainCache() {
        int result = Messages.showYesNoDialog(this,
                $i18n("idf.toolchain.cache.rebuild.confirm.msg"),
                $i18n("idf.toolchain.cache.rebuild.confirm.title"),
                Messages.getQuestionIcon());
        if (result != Messages.YES) {
            return;
        }
        IdfToolchainCacheService cacheService = ApplicationManager.getApplication()
                .getService(IdfToolchainCacheService.class);
        cacheService.rebuildAll(ModalTaskOwner.component(this));
        toolchainBox.reload();
        NOTIFICATION_GROUP.createNotification(
                $i18n("idf.toolchain.cache.rebuild.ok"),
                $i18n("idf.toolchain.cache.rebuild.ok.msg"),
                NotificationType.INFORMATION).notify(null);
    }

    /**
     * @return 校验错误文案，null 表示可以确认。
     */
    @Nullable
    public String validateForm() {
        if (!toolchainLoadFinished) {
            return $i18n("idf.open.project.toolchain.not.ready");
        }
        if (!toolchainReady || !(toolchainBox.getSelectedItem() instanceof IdfToolchain)) {
            return $i18n("idf.open.project.toolchain.empty");
        }
        String buildDir = buildDirField.getText().trim();
        if (buildDir.isEmpty()
                || ".".equals(buildDir)
                || "..".equals(buildDir)
                || !BUILD_DIR_NAME.matcher(buildDir).matches()) {
            return $i18n("idf.open.project.build.dir.invalid");
        }
        Object target = targetBox.getSelectedItem();
        if (target == null || StringUtils.isEmpty(String.valueOf(target))) {
            return $i18n("idf.open.project.target.empty");
        }
        return null;
    }

    @Nullable
    public IdfOpenProjectConfig getConfig() {
        if (!(toolchainBox.getSelectedItem() instanceof IdfToolchain idfToolchain)) {
            return null;
        }
        String buildDir = buildDirField.getText().trim();
        String target = String.valueOf(targetBox.getSelectedItem());
        boolean appendTargetFlag = !resolvedTarget.found();
        return new IdfOpenProjectConfig(projectDir.toString(),
                idfToolchain.getToolchain().getEnvironment(),
                idfToolchain.getName(),
                target,
                buildDir,
                IdfOpenProjectConfig.DEFAULT_PROFILE_NAME,
                appendTargetFlag,
                idfToolchain.getEnv());
    }

    public JComponent getPreferredFocusedComponent() {
        return toolchainBox;
    }

}
