package org.btik.espidf.project.generator.toolchain;

import com.intellij.execution.ExecutionException;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;
import com.intellij.platform.ide.progress.ModalTaskOwner;
import com.intellij.ui.components.JBTextField;
import org.apache.commons.lang3.StringUtils;
import org.btik.espidf.conf.IdfToolchainCacheEntry;
import org.btik.espidf.conf.IdfToolchainCacheManager;
import org.btik.espidf.util.ToolChainTool;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

import static org.btik.espidf.service.IdfEnvironmentService.IDF_PATH;
import static org.btik.espidf.util.I18nMessage.$i18nF;

abstract class ToolchainImportDialog extends DialogWrapper {
    protected final JBTextField toolChainName = new JBTextField();
    private IdfToolchainCacheEntry validatedEntry;

    protected ToolchainImportDialog(Component parent, @NotNull String title) {
        super(parent, true);
        setTitle(title);
    }

    public abstract String getScriptPath();

    @Override
    protected Action @NotNull [] createActions() {
        return new Action[]{getOKAction(), getCancelAction()};
    }

    @Override
    protected final void doOKAction() {
        String scriptPath = getScriptPath();
        String errorMessage;
        try {
            Path script = Path.of(scriptPath);
            String stamp = IdfToolchainCacheManager.computeStamp(scriptPath);
            if (stamp == null || !Files.isRegularFile(script) || !Files.isReadable(script)) {
                throw new IOException("Cannot read activation script: " + scriptPath);
            }
            Path fileNamePath = script.getFileName();
            String fileName = fileNamePath == null ? scriptPath : fileNamePath.toString();
            ModalTaskOwner owner = ModalTaskOwner.component(toolChainName);
            var environment = ToolChainTool.readLocalEnvironmentScript(scriptPath, fileName, owner);
            if (isIdfInstallation(environment.get(IDF_PATH))) {
                String name = StringUtils.defaultIfEmpty(getToolChainName(), fileName);
                validatedEntry = IdfToolchainCacheManager.createEntry(scriptPath, stamp, name, environment, owner);
                super.doOKAction();
                return;
            }
            errorMessage = $i18nF("idf.environment.script.choose.activation", fileName);
        } catch (IOException | ExecutionException | InvalidPathException e) {
            Logger.getInstance(ToolchainImportDialog.class).warn("Cannot load " + scriptPath, e);
            errorMessage = $i18nF("idf.environment.script.choose.activation", new java.io.File(scriptPath).getName());
        }
        Messages.showErrorDialog(toolChainName, errorMessage, getTitle());
    }

    static boolean isIdfInstallation(String idfPath) {
        if (StringUtils.isBlank(idfPath)) {
            return false;
        }
        try {
            Path root = Path.of(idfPath);
            return Files.isDirectory(root) && Files.isRegularFile(root.resolve("tools/idf.py"));
        } catch (InvalidPathException e) {
            return false;
        }
    }

    IdfToolchainCacheEntry getValidatedEntry() {
        return validatedEntry;
    }

    public String getToolChainName() {
        return toolChainName.getText().trim();
    }
}
