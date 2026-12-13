package org.btik.espidf.run.config.gdbinit;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.SimpleColoredComponent;
import com.intellij.ui.SimpleTextAttributes;
import org.apache.commons.lang3.StringUtils;
import org.btik.espidf.service.IdfProjectConfigService;
import org.btik.espidf.state.model.IdfProfileInfo;
import org.btik.espidf.ui.componets.TwoLineListCellRenderer;

import static org.btik.espidf.util.ListCellRendererAttr.*;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.plaf.basic.BasicComboBoxEditor;
import java.awt.*;
import java.util.List;

public class GdbSymbolsPathBox extends ComboBox<GdbInitProfileInfo> {
    public static final String GDB_INIT_PATH_IN_BUILD = "/gdbinit/symbols";
    private Project project;

    private final GdbInitProfileInfoEditor gdbInitProfileInfoEditor;

    private String buildDir;


    public GdbSymbolsPathBox(@NotNull Project project) {
        gdbInitProfileInfoEditor = new GdbInitProfileInfoEditor();
        setEditor(gdbInitProfileInfoEditor);
        setEditable(true);
        setLightWeightPopupEnabled(true);
        setRenderer(new GdbInitProfileInfoRenderer());
        addPopupMenuListener(new PopupMenuListener() {

            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Object selectedItem = getSelectedItem();
                GdbInitProfileInfo lastSelectedItem = null;
                if (selectedItem instanceof GdbInitProfileInfo gdbInitProfileInfo) {
                    lastSelectedItem = gdbInitProfileInfo;
                }
                removeAllItems();
                if (lastSelectedItem != null) {
                    getEditor().setItem(lastSelectedItem.path());
                }
                IdfProjectConfigService idfProjectConfigService = project.getService(IdfProjectConfigService.class);
                List<IdfProfileInfo> idfProfileInfoList = idfProjectConfigService.getIdfProfileInfoList();
                for (IdfProfileInfo idfProfileInfo : idfProfileInfoList) {
                    addItem(new GdbInitProfileInfo(
                            idfProfileInfo.getBuildDir() + GDB_INIT_PATH_IN_BUILD,
                            idfProfileInfo.getTarget(), idfProfileInfo.getBuildDir(), idfProfileInfo.getDisplayName()));
                }
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {

            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {

            }
        });
    }


    static class GdbInitProfileInfoRenderer extends TwoLineListCellRenderer<GdbInitProfileInfo> {

        @Override
        protected void appendPrimary(SimpleColoredComponent component, GdbInitProfileInfo value) {
            component.append(value.path(), SimpleTextAttributes.REGULAR_ATTRIBUTES);
        }

        @Override
        protected boolean appendSecondary(SimpleColoredComponent component, GdbInitProfileInfo value) {
            component.append(StringUtils.defaultString(value.target()), GRAY_ITALIC_SMALL_ATTRIBUTES);
            component.append(" ");
            component.append(StringUtils.defaultString(value.profileName()), GRAY_ITALIC_SMALL_ATTRIBUTES);
            return true;
        }

        @Override
        protected @Nullable String accessibleName(GdbInitProfileInfo value) {
            return value.path();
        }
    }

    static class GdbInitProfileInfoEditor extends BasicComboBoxEditor {
        public JTextField getTextField() {
            return editor;
        }
    }

    public void setCmakeBuildDir(String text, boolean updateText) {
        this.buildDir = text;
        if (updateText) {
            gdbInitProfileInfoEditor.getTextField().setText(text + GDB_INIT_PATH_IN_BUILD);
        }

    }

    public void setEditorText(String text) {
        gdbInitProfileInfoEditor.getTextField().setText(text);
    }

    public String getEditorText() {
        return gdbInitProfileInfoEditor.getTextField().getText();
    }

    public String getBuildDir() {
        return buildDir;
    }
}
