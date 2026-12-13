package org.btik.espidf.project.open;

import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.ValidationInfo;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.nio.file.Path;

import static org.btik.espidf.util.I18nMessage.$i18n;

/**
 * 打开已有 ESP-IDF 项目时的拦截向导。
 */
public class IdfOpenProjectDialog extends DialogWrapper {

    private final IdfOpenProjectPanel panel;

    public IdfOpenProjectDialog(Path projectDir, IdfSdkconfigDefaults.ResolvedTarget resolvedTarget) {
        super(true);
        setTitle($i18n("idf.open.project.title"));
        panel = new IdfOpenProjectPanel(projectDir, resolvedTarget, this::revalidate);
        init();
        getOKAction().setEnabled(false);
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
        return panel;
    }

    @Override
    protected @Nullable ValidationInfo doValidate() {
        String error = panel.validateForm();
        return error == null ? null : new ValidationInfo(error);
    }

    @Override
    public @Nullable JComponent getPreferredFocusedComponent() {
        return panel.getPreferredFocusedComponent();
    }

    @Override
    protected void doOKAction() {
        if (panel.validateForm() != null) {
            return;
        }
        super.doOKAction();
    }

    private void revalidate() {
        if (isDisposed()) {
            return;
        }
        initValidation();
        getOKAction().setEnabled(panel.validateForm() == null);
    }

    @Nullable
    public IdfOpenProjectConfig getConfig() {
        return panel.getConfig();
    }
}
