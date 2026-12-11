package org.btik.espidf.project.generator.toolchain;

import com.intellij.execution.ExecutionException;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.openapi.ui.VerticalFlowLayout;
import com.intellij.platform.ide.progress.ModalTaskOwner;
import com.intellij.ui.components.JBPanel;
import com.intellij.ui.components.JBTextField;
import org.apache.commons.lang3.StringUtils;
import org.btik.espidf.conf.IdfToolchainCacheEntry;
import org.btik.espidf.conf.IdfToolchainCacheManager;
import org.btik.espidf.ui.componets.GridPanel;
import org.btik.espidf.ui.componets.TextFieldFileChooser;
import org.btik.espidf.util.ToolChainTool;
import org.btik.espidf.util.UIUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

import static org.btik.espidf.service.IdfEnvironmentService.IDF_PATH;
import static org.btik.espidf.util.I18nMessage.$i18n;
import static org.btik.espidf.util.I18nMessage.$i18nF;

public class CustomScriptDialog extends DialogWrapper {
    private final TextFieldFileChooser scriptBrowserButton = new TextFieldFileChooser();
    private final JBTextField toolChainName = new JBTextField();
    private IdfToolchainCacheEntry validatedEntry;

    public CustomScriptDialog(Component parent, @NotNull String title) {
        super(parent, true);
        this.setTitle(title);
        init();
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
        JBPanel<?> panel = new JBPanel<>(new VerticalFlowLayout(0, 2));
        GridPanel gridPanel = new GridPanel(2, 2);
        var descriptor = FileChooserDescriptorFactory.singleFile().withTitle($i18n("idf.select.script.file"));
        scriptBrowserButton.addActionListener(null, descriptor);
        gridPanel.addNewFormRow("idf.custom.script.path", scriptBrowserButton, true);
        gridPanel.addNewFormRow("idf.toolchain.name", toolChainName, true);
        panel.add(gridPanel, BorderLayout.WEST);
        UIUtils.setWidth(gridPanel, 500);
        return panel;
    }

    @Override
    protected Action @NotNull [] createActions() {
        return new Action[]{getOKAction(), getCancelAction()};
    }

    @Override
    protected @Nullable ValidationInfo doValidate() {
        String scriptPath = getScriptPath();
        if (StringUtils.isEmpty(scriptPath)) {
            return new ValidationInfo($i18n("idf.custom.script.path.empty"), scriptBrowserButton);
        }
        try {
            if (!Files.isRegularFile(Path.of(scriptPath))) {
                return new ValidationInfo($i18n("idf.path.not.exist"), scriptBrowserButton);
            }
        } catch (InvalidPathException e) {
            return new ValidationInfo($i18n("idf.path.not.exist"), scriptBrowserButton);
        }
        return super.doValidate();
    }

    @Override
    protected void doOKAction() {
        String scriptPath = getScriptPath();
        String errorMessage;
        try {
            String stamp = IdfToolchainCacheManager.requireScriptStamp(scriptPath);
            Path fileNamePath = Path.of(scriptPath).getFileName();
            String fileName = fileNamePath == null ? scriptPath : fileNamePath.toString();
            ModalTaskOwner owner = ModalTaskOwner.component(scriptBrowserButton);
            var environment = ToolChainTool.readLocalEnvironmentScript(scriptPath, fileName, owner);
            if (StringUtils.isNotEmpty(environment.get(IDF_PATH))) {
                String name = StringUtils.defaultIfEmpty(getToolChainName(), fileName);
                validatedEntry = IdfToolchainCacheManager.createEntry(scriptPath, stamp, name, environment, owner);
                super.doOKAction();
                return;
            }
            errorMessage = $i18nF("idf.environment.script.choose.activation", fileName);
        } catch (IOException | ExecutionException | InvalidPathException e) {
            errorMessage = ToolChainTool.environmentLoadErrorMessage(scriptPath, e, "idf.environment.script.choose.activation");
        }
        Messages.showErrorDialog(scriptBrowserButton, errorMessage, getTitle());
    }

    public String getScriptPath() {
        return scriptBrowserButton.getText().trim();
    }

    IdfToolchainCacheEntry getValidatedEntry() {
        return validatedEntry;
    }

    public String getToolChainName() {
        return toolChainName.getText();
    }
}
