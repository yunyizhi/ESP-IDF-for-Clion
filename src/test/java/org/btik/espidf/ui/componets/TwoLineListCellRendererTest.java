package org.btik.espidf.ui.componets;

import com.intellij.ui.SimpleColoredComponent;
import com.intellij.ui.SimpleTextAttributes;
import org.jetbrains.annotations.NotNull;
import org.junit.Test;

import javax.swing.*;
import java.awt.*;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TwoLineListCellRendererTest {

    private static @NotNull TwoLineListCellRenderer<String> renderer(boolean singleLineInDisplayArea) {
        return new TwoLineListCellRenderer<>() {
            @Override
            protected void appendPrimary(SimpleColoredComponent component, String value) {
                component.append(value, SimpleTextAttributes.REGULAR_ATTRIBUTES);
            }

            @Override
            protected boolean appendSecondary(SimpleColoredComponent component, String value) {
                component.append(value + " secondary", SimpleTextAttributes.REGULAR_ATTRIBUTES);
                return true;
            }

            @Override
            protected boolean singleLineInDisplayArea() {
                return singleLineInDisplayArea;
            }
        };
    }

    private static int height(Component component) {
        return component.getPreferredSize().height;
    }

    @Test
    public void displayAreaRendersPrimaryLineOnly() {
        TwoLineListCellRenderer<String> renderer = renderer(true);
        JList<String> list = new JList<>(new String[]{"v5.5"});

        int displayAreaHeight = height(renderer.getListCellRendererComponent(list, "v5.5", -1, false, false));
        int listItemHeight = height(renderer.getListCellRendererComponent(list, "v5.5", 0, false, false));

        assertTrue("显示区应比两行列表项矮", displayAreaHeight < listItemHeight);
    }

    @Test
    public void displayAreaCanOptIntoTwoLines() {
        TwoLineListCellRenderer<String> renderer = renderer(false);
        JList<String> list = new JList<>(new String[]{"v5.5"});

        int displayAreaHeight = height(renderer.getListCellRendererComponent(list, "v5.5", -1, false, false));
        int listItemHeight = height(renderer.getListCellRendererComponent(list, "v5.5", 0, false, false));

        assertEquals("关闭单行开关后显示区应与列表项同高", listItemHeight, displayAreaHeight);
    }
}
