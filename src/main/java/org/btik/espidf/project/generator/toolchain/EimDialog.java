package org.btik.espidf.project.generator.toolchain;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.openapi.ui.VerticalFlowLayout;
import com.intellij.ui.SimpleColoredComponent;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.components.JBPanel;
import org.apache.commons.lang3.StringUtils;
import org.btik.espidf.ui.componets.DisabledEditor;
import org.btik.espidf.ui.componets.GridPanel;
import org.btik.espidf.ui.componets.TextFieldFileChooser;
import org.btik.espidf.ui.componets.TwoLineListCellRenderer;
import org.btik.espidf.util.UIUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.btik.espidf.ui.componets.DocumentChangeListener.bindDocChange;
import static org.btik.espidf.ui.componets.SelectedItemListener.selectedListener;
import static org.btik.espidf.util.I18nMessage.$i18n;
import static org.btik.espidf.util.I18nMessage.$i18nF;
import static org.btik.espidf.util.ListCellRendererAttr.GRAY_ITALIC_SMALL_ATTRIBUTES;
import static org.btik.espidf.util.OsUtil.IS_WINDOWS;

public class EimDialog extends ToolchainImportDialog {
    private static final String EIM_IDF_JSON = "eim_idf.json";
    private static final Logger LOG = Logger.getInstance(EimDialog.class);
    private final TextFieldFileChooser eimToolsFolderBrowserButton = new TextFieldFileChooser();
    private final ComboBox<EimIdfItemInfo> eimIdfItemInfoComboBox = new ComboBox<>();

    public EimDialog(Component parent, @NotNull String title) {
        super(parent, title);
        init();
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
        JBPanel<?> panel = new JBPanel<>(new VerticalFlowLayout(0, 2));
        GridPanel gridPanel = new GridPanel(3, 2);
        var descriptor = FileChooserDescriptorFactory.singleFile()
                .withExtensionFilter("json")
                .withFileFilter(file -> EIM_IDF_JSON.equals(file.getName()))
                .withTitle($i18n("idf.select.eim.json.path"))
                .withDescription($i18n("idf.select.eim.json.path.desc"));
        eimToolsFolderBrowserButton.addFileSelectionListener(null, descriptor, (file, pathChanged) -> {
            if (!pathChanged) {
                refreshIdfs();
            }
        });
        gridPanel.addNewFormRow("idf.eim.json.path", eimToolsFolderBrowserButton, true);
        gridPanel.addNewFormRow("idf.framework", eimIdfItemInfoComboBox, true);
        gridPanel.addNewFormRow("idf.toolchain.name", toolChainName, true);

        eimIdfItemInfoComboBox.setRenderer(new EimItemListCellRenderer());
        eimIdfItemInfoComboBox.setEditable(true);
        eimIdfItemInfoComboBox.setEditor(new DisabledEditor());
        eimIdfItemInfoComboBox.setLightWeightPopupEnabled(true);
        bindDocChange(eimToolsFolderBrowserButton, e -> refreshIdfs());
        initDefaultEimJson();
        syncToolChainName();
        eimIdfItemInfoComboBox.addItemListener(selectedListener(e -> syncToolChainName()));
        UIUtils.setWidth(eimIdfItemInfoComboBox, 300);
        panel.add(gridPanel, BorderLayout.WEST);
        UIUtils.setWidth(gridPanel, 500);
        return panel;
    }

    @Override
    protected @Nullable ValidationInfo doValidate() {
        String eimJsonPath = eimToolsFolderBrowserButton.getText().trim();
        if (StringUtils.isEmpty(eimJsonPath)) {
            return new ValidationInfo($i18n("idf.eim.json.empty"), eimToolsFolderBrowserButton);
        }
        Path path = parsePath(eimJsonPath);
        if (path == null || !isEimConfigFile(path) || eimIdfItemInfoComboBox.getItemCount() == 0) {
            Path fileName = path == null ? null : path.getFileName();
            String message = $i18nF("idf.eim.json.load.failed", fileName == null ? eimJsonPath : fileName.toString());
            return new ValidationInfo(message, eimToolsFolderBrowserButton);
        }
        Object selectedItem = eimIdfItemInfoComboBox.getSelectedItem();
        if (!(selectedItem instanceof EimIdfItemInfo eimIdfItemInfo)) {
            return new ValidationInfo($i18n("idf.not.selected"), eimIdfItemInfoComboBox);
        }
        Path activationScript = parsePath(eimIdfItemInfo.activationScript);
        if (activationScript == null || !Files.isRegularFile(activationScript)) {
            return new ValidationInfo($i18nF("idf.eim.active.script.not.exists", eimIdfItemInfo.activationScript), eimIdfItemInfoComboBox);
        }
        Path idfPath = parsePath(eimIdfItemInfo.path);
        if (idfPath == null || !Files.isDirectory(idfPath)) {
            return new ValidationInfo($i18nF("idf.eim.path.not.exists", eimIdfItemInfo.path), eimIdfItemInfoComboBox);
        }

        return super.doValidate();
    }

    @Override
    public String getScriptPath() {
        Object selectedItem = eimIdfItemInfoComboBox.getSelectedItem();
        if (!(selectedItem instanceof EimIdfItemInfo eimIdfItemInfo)) {
            return null;
        }
        return StringUtils.trim(eimIdfItemInfo.activationScript());
    }

    /**
     * 默认定位 EIM 工具目录；若目录下（或其父目录下）已存在 eim_idf.json，则直接选中该文件。
     */
    private void initDefaultEimJson() {
        File toolsDir = eimDefaultToolsDir();
        eimToolsFolderBrowserButton.setRootDir(toolsDir);
        File eimJson = findEimJson(toolsDir);
        if (eimJson != null) {
            eimToolsFolderBrowserButton.setText(eimJson.getAbsolutePath());
        }
    }

    private static @Nullable File eimDefaultToolsDir() {
        String idfToolsPath = System.getenv("IDF_TOOLS_PATH");
        if (StringUtils.isNotBlank(idfToolsPath)) {
            File dir = new File(idfToolsPath);
            return dir.isDirectory() ? dir : null;
        }
        File dir = IS_WINDOWS
                ? new File("C:\\Espressif\\tools")
                : new File(System.getProperty("user.home"), ".espressif" + File.separator + "tools");
        return dir.isDirectory() ? dir : null;
    }

    private static @Nullable File findEimJson(@Nullable File toolsDir) {
        if (toolsDir == null) {
            return null;
        }
        File inToolsDir = new File(toolsDir, EIM_IDF_JSON);
        if (inToolsDir.isFile()) {
            return inToolsDir;
        }
        // EIM 也可能把安装记录写在 tools 的父目录，如 ~/.espressif/eim_idf.json
        File parentDir = toolsDir.getParentFile();
        if (parentDir == null) {
            return null;
        }
        File alongsideToolsDir = new File(parentDir, EIM_IDF_JSON);
        return alongsideToolsDir.isFile() ? alongsideToolsDir : null;
    }

    private void syncToolChainName() {
        Object item = eimIdfItemInfoComboBox.getSelectedItem();
        if (!(item instanceof EimIdfItemInfo eimIdfItemInfo)) {
            return;
        }
        if (StringUtils.isEmpty(toolChainName.getText())) {
            toolChainName.setText("ESP-IDF " + eimIdfItemInfo.name());
        }
    }

    private void refreshIdfs() {
        eimIdfItemInfoComboBox.removeAllItems();
        Path path = parsePath(eimToolsFolderBrowserButton.getText());
        if (path == null || !isEimConfigFile(path)) {
            return;
        }

        try {
            readInstalledIdfs(path).forEach(eimIdfItemInfoComboBox::addItem);
        } catch (IOException | JsonParseException e) {
            LOG.warn("Could not load EIM configuration " + path, e);
        }
    }

    static boolean isEimConfigFile(Path path) {
        Path name = path.getFileName();
        return name != null && EIM_IDF_JSON.equals(name.toString()) && Files.isRegularFile(path);
    }

    static List<EimIdfItemInfo> readInstalledIdfs(Path path) throws IOException {
        try (var reader = Files.newBufferedReader(path)) {
            Gson gson = new Gson();
            EimConfig config = gson.fromJson(reader, EimConfig.class);
            if (config == null || config.idfInstalled() == null) {
                return List.of();
            }
            List<EimIdfItemInfo> installations = new ArrayList<>();
            for (JsonElement element : config.idfInstalled()) {
                if (!element.isJsonObject()) {
                    continue;
                }
                try {
                    EimIdfItemInfo item = gson.fromJson(element, EimIdfItemInfo.class);
                    if (StringUtils.isNotBlank(item.name())) {
                        installations.add(item);
                    }
                } catch (JsonParseException e) {
                    LOG.debug("Skipping malformed EIM installation in " + path, e);
                }
            }
            return installations;
        }
    }

    private static @Nullable Path parsePath(@Nullable String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        try {
            return Path.of(value.trim());
        } catch (InvalidPathException e) {
            return null;
        }
    }

    private record EimConfig(List<JsonElement> idfInstalled) {
    }

    public record EimIdfItemInfo(String activationScript, String id, String idfToolsPath, String name, String path,
                                 String python) {
        @Override
        public @NonNull String toString() {
            return name;
        }
    }


    public static class EimItemListCellRenderer extends TwoLineListCellRenderer<EimIdfItemInfo> {

        @Override
        protected void appendPrimary(SimpleColoredComponent component, EimIdfItemInfo value) {
            component.append(value.name(), SimpleTextAttributes.REGULAR_ATTRIBUTES);
        }

        @Override
        protected boolean appendSecondary(SimpleColoredComponent component, EimIdfItemInfo value) {
            if (StringUtils.isEmpty(value.path())) {
                return false;
            }
            component.append(value.path(), GRAY_ITALIC_SMALL_ATTRIBUTES);
            return true;
        }

        @Override
        protected @Nullable String accessibleName(EimIdfItemInfo value) {
            return value.name();
        }
    }
}
