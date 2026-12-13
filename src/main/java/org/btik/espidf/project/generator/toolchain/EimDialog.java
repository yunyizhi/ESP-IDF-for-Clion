package org.btik.espidf.project.generator.toolchain;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.openapi.ui.VerticalFlowLayout;
import com.intellij.ui.SimpleColoredComponent;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.components.JBPanel;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.JBUI;
import org.apache.commons.lang3.StringUtils;
import org.btik.espidf.ui.componets.DisabledEditor;
import org.btik.espidf.ui.componets.GridPanel;
import org.btik.espidf.ui.componets.TextFieldFileChooser;
import org.btik.espidf.util.UIUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import javax.swing.*;
import java.awt.*;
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

public class EimDialog extends DialogWrapper {
    private static final String EIM_IDF_JSON = "eim_idf.json";
    private static final Logger LOG = Logger.getInstance(EimDialog.class);
    private final TextFieldFileChooser eimToolsFolderBrowserButton = new TextFieldFileChooser();
    private final JBTextField toolChainName = new JBTextField();
    private final ComboBox<EimIdfItemInfo> eimIdfItemInfoComboBox = new ComboBox<>();

    protected EimDialog(Component parent, @NotNull String title) {
        super(parent, true);
        this.setTitle(title);
        init();
    }

    @Override
    protected Action @NotNull [] createActions() {
        return new Action[]{getOKAction(), getCancelAction()};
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
        eimIdfItemInfoComboBox.addItemListener(selectedListener(e -> {
            Object item = e.getItem();
            if (!(item instanceof EimIdfItemInfo eimIdfItemInfo)) {
                return;
            }
            if (StringUtils.isEmpty(toolChainName.getText())) {
                toolChainName.setText("ESP-IDF " + eimIdfItemInfo.name());
            }
        }));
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

    public String getToolChainName() {
        return toolChainName.getText();
    }

    public String getScriptPath() {
        Object selectedItem = eimIdfItemInfoComboBox.getSelectedItem();
        if (!(selectedItem instanceof EimIdfItemInfo eimIdfItemInfo)) {
            return null;
        }
        return StringUtils.trim(eimIdfItemInfo.activationScript());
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


    public static class EimItemListCellRenderer implements ListCellRenderer<EimIdfItemInfo> {

        @Override
        public Component getListCellRendererComponent(JList<? extends EimIdfItemInfo> list, EimIdfItemInfo idfInfo, int index, boolean isSelected, boolean cellHasFocus) {
            if (idfInfo == null) {
                return new JPanel(new BorderLayout());
            }
            JPanel panel = new JPanel(new BorderLayout());
            panel.getAccessibleContext().setAccessibleName(idfInfo.name());
            panel.setOpaque(true);
            panel.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));

            Color bg = isSelected ? list.getSelectionBackground() : list.getBackground();
            panel.setBackground(bg);

            SimpleColoredComponent primary = new SimpleColoredComponent();
            primary.setOpaque(false); // 透明背景，继承 panel 背景
            primary.setIpad(JBUI.emptyInsets());
            primary.append(idfInfo.name(), SimpleTextAttributes.REGULAR_ATTRIBUTES);
            SimpleColoredComponent secondary = new SimpleColoredComponent();
            secondary.setOpaque(false);
            secondary.setIpad(JBUI.emptyInsets()); // 更小内边距
            secondary.append(StringUtils.defaultString(idfInfo.path()), GRAY_ITALIC_SMALL_ATTRIBUTES);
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
