package org.btik.espidf.ui.componets;

import com.intellij.ui.SimpleColoredComponent;
import com.intellij.util.ui.JBUI;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;

/**
 * 主行 + 副标题的两行列表项渲染器。
 *
 * <p>弹出列表按两行渲染；{@code index < 0} 的 ComboBox 显示区只渲染主行。
 * 这是因为 {@code BasicComboBoxUI#getDisplaySize()} 会按渲染器在 {@code index = -1}
 * 时的高度计算输入框首选尺寸，两行内容会把输入框撑成两行高。</p>
 *
 * <p>组件实例在多次渲染间复用，符合 Swing 渲染器惯例。</p>
 *
 * @param <T> 列表项类型
 */
public abstract class TwoLineListCellRenderer<T> implements ListCellRenderer<T> {

    private final JPanel panel = new JPanel(new BorderLayout());
    private final JPanel textPanel = new JPanel();
    private final SimpleColoredComponent primary = new SimpleColoredComponent();
    private final SimpleColoredComponent secondary = new SimpleColoredComponent();

    protected TwoLineListCellRenderer() {
        panel.setOpaque(true);
        panel.setBorder(JBUI.Borders.empty(2, 2));
        primary.setOpaque(false);
        primary.setIpad(JBUI.emptyInsets());
        secondary.setOpaque(false);
        secondary.setIpad(JBUI.emptyInsets());
        textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
        textPanel.setOpaque(false);
        textPanel.add(primary);
        textPanel.add(secondary);
        panel.add(textPanel, BorderLayout.CENTER);
    }

    /**
     * 追加主行内容，显示区与弹出列表共用。
     */
    protected abstract void appendPrimary(@NotNull SimpleColoredComponent component, @NotNull T value);

    /**
     * 追加副标题内容，默认只在弹出列表中显示。
     *
     * @return 是否追加了内容；返回 false 表示该项没有副标题
     */
    protected boolean appendSecondary(@NotNull SimpleColoredComponent component, @NotNull T value) {
        return false;
    }

    /**
     * 显示区是否也只渲染主行，默认 true。
     *
     * <p>覆盖为 false 时显示区会渲染两行，使用该渲染器的 ComboBox 随之变成两行高，
     * 只在确实需要两行显示区时使用。</p>
     */
    protected boolean singleLineInDisplayArea() {
        return true;
    }

    /**
     * 无障碍名称，默认没有。
     */
    protected @Nullable String accessibleName(@NotNull T value) {
        return null;
    }

    @Override
    public Component getListCellRendererComponent(JList<? extends T> list, T value, int index,
                                                  boolean isSelected, boolean cellHasFocus) {
        panel.setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
        primary.clear();
        secondary.clear();
        if (value == null) {
            primary.setVisible(false);
            secondary.setVisible(false);
            panel.getAccessibleContext().setAccessibleName("");
            return panel;
        }
        primary.setVisible(true);
        appendPrimary(primary, value);
        // index < 0 是 ComboBox 显示区，副标题会撑高输入框
        boolean showSecondary = (index >= 0 || !singleLineInDisplayArea())
                && appendSecondary(secondary, value);
        secondary.setVisible(showSecondary);
        panel.getAccessibleContext().setAccessibleName(StringUtils.defaultString(accessibleName(value)));
        return panel;
    }
}
