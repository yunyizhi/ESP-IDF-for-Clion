package org.btik.espidf.toolwindow.settings;

import com.intellij.ui.SimpleColoredComponent;
import com.intellij.ui.SimpleTextAttributes;
import org.btik.espidf.icon.EspIdfIcon;
import org.btik.espidf.toolwindow.settings.model.SerialPortInfo;
import org.btik.espidf.ui.componets.TwoLineListCellRenderer;
import org.jetbrains.annotations.Nullable;

import static org.btik.espidf.util.ListCellRendererAttr.*;

public class SerialPortCellRenderer extends TwoLineListCellRenderer<SerialPortInfo> {

    @Override
    protected void appendPrimary(SimpleColoredComponent component, SerialPortInfo value) {
        component.setIcon(value.getVendorId() != -1 ? EspIdfIcon.USB : EspIdfIcon.SERIAL_PORT);
        component.append(value.getComPort(), SimpleTextAttributes.REGULAR_ATTRIBUTES);
        component.append("    ");
        if (value.getProductName() != null) {
            component.append(value.getProductName(), SimpleTextAttributes.GRAY_SMALL_ATTRIBUTES);
        }
    }

    @Override
    protected boolean appendSecondary(SimpleColoredComponent component, SerialPortInfo value) {
        boolean appended = false;
        if (value.getVendorName() != null) {
            component.append(value.getVendorName(), SimpleTextAttributes.GRAY_SMALL_ATTRIBUTES);
            component.append(" :", SimpleTextAttributes.GRAY_SMALL_ATTRIBUTES);
            appended = true;
        }
        if (value.getDescriptivePortName() != null) {
            component.append(value.getDescriptivePortName(), GRAY_ITALIC_SMALL_ATTRIBUTES);
            appended = true;
        }
        return appended;
    }

    @Override
    protected @Nullable String accessibleName(SerialPortInfo value) {
        return value.getComPort();
    }
}
