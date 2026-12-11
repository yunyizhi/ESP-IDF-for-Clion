package org.btik.espidf.ui.componets;

import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComponentWithBrowseButton;
import com.intellij.openapi.ui.TextComponentAccessor;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.function.BiConsumer;

/**
 * @author lustre
 * @since 2024/9/10 1:42
 */
public class TextFieldFileChooser extends TextFieldWithBrowseButton {
    private FileChooserDescriptor descriptor;

    public void addActionListener(@Nullable Project project, FileChooserDescriptor descriptor) {
        super.addActionListener(new ComponentWithBrowseButton.BrowseFolderActionListener<>(this, project,
                descriptor, TextComponentAccessor.TEXT_FIELD_SELECTED_TEXT));
        this.descriptor = descriptor;
    }

    /**
     * Reports the selected file and whether its path changed the text field.
     */
    public void addFileSelectionListener(@Nullable Project project, @NotNull FileChooserDescriptor descriptor,
                                         @NotNull BiConsumer<@NotNull VirtualFile, @NotNull Boolean> selectionListener) {
        this.descriptor = descriptor;
        super.addActionListener(event -> {
            String currentPath = getText().trim();
            VirtualFile initialFile = currentPath.isEmpty() ? null
                    : LocalFileSystem.getInstance().findFileByPath(FileUtil.toSystemIndependentName(currentPath));
            FileChooser.chooseFile(descriptor, project, this, initialFile, selectedFile -> {
                String selectedPath = FileUtil.toSystemDependentName(selectedFile.getPath());
                boolean pathChanged = !selectedPath.equals(getText());
                if (pathChanged) {
                    setText(selectedPath);
                }
                selectionListener.accept(selectedFile, pathChanged);
            });
        });
    }

    public void setRootDir(File rootDir) {
        if (rootDir == null || descriptor == null) {
            return;
        }
        VirtualFile virtualFile = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(rootDir);
        if (virtualFile != null) {
            descriptor.setRoots(virtualFile);
        }
    }
}
