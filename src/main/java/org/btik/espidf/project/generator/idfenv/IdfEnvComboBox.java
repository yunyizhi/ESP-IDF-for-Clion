package org.btik.espidf.project.generator.idfenv;

import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.SimpleColoredComponent;
import com.intellij.ui.SimpleTextAttributes;
import org.apache.commons.lang3.StringUtils;
import org.btik.espidf.ui.componets.DisabledEditor;
import org.btik.espidf.ui.componets.TwoLineListCellRenderer;
import org.jetbrains.annotations.Nullable;

import static org.btik.espidf.util.ListCellRendererAttr.GRAY_ITALIC_SMALL_ATTRIBUTES;

public class IdfEnvComboBox extends ComboBox<IdfEnvConf> {
    public IdfEnvComboBox() {
        setEditable(true);
        setEditor(new DisabledEditor());
        setRenderer(new IdfEnvCellRenderer());

    }

    static class IdfEnvCellRenderer extends TwoLineListCellRenderer<IdfEnvConf> {

        @Override
        protected void appendPrimary(SimpleColoredComponent component, IdfEnvConf value) {
            component.append(value.getPath(), SimpleTextAttributes.REGULAR_ATTRIBUTES);
        }

        @Override
        protected boolean appendSecondary(SimpleColoredComponent component, IdfEnvConf value) {
            if (StringUtils.isEmpty(value.getVersion())) {
                return false;
            }
            component.append(value.getVersion(), GRAY_ITALIC_SMALL_ATTRIBUTES);
            return true;
        }

        @Override
        protected @Nullable String accessibleName(IdfEnvConf value) {
            return value.getPath();
        }
    }
}
