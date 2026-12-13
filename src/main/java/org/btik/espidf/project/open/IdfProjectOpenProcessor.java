package org.btik.espidf.project.open;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Computable;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.projectImport.ProjectOpenProcessor;
import com.intellij.util.ui.UIUtil;
import com.jetbrains.cidr.cpp.cmake.CMakeProjectOpenProcessor;
import kotlin.coroutines.Continuation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;

/**
 * 打开目录时先于 CMake 处理器命中，仅拦截尚未配置的 ESP-IDF CMake 项目。
 * <p>
 * 确认向导后把配置登记到 {@link IdfOpenProjectConfigService}，再尾调用 CMake 处理器，
 * 保持 CLion 原生的打开流程；取消向导时等同于普通 CMake 打开。
 */
public class IdfProjectOpenProcessor extends ProjectOpenProcessor {

    private static final Logger LOG = Logger.getInstance(IdfProjectOpenProcessor.class);

    private static volatile ProjectOpenProcessor cmakeProcessor;

    @Override
    public @NotNull String getName() {
        return "ESP-IDF";
    }

    @Override
    public boolean canOpenProject(@NotNull VirtualFile dir) {
        if (!IdfOpenProjectSettings.isInterceptionEnabled()) {
            return false;
        }
        if (isCommandLineWithoutDialog()) {
            return false;
        }
        if (!IdfProjectOpenDetector.isIdfProject(dir)) {
            return false;
        }
        if (IdfProjectOpenDetector.isAlreadyConfigured(dir)) {
            return false;
        }
        try {
            return !IdfProjectOpenDetector.isProjectAlreadyOpen(dir.toNioPath());
        } catch (Exception e) {
            return true;
        }
    }

    @Override
    public boolean isProjectFile(@NotNull VirtualFile file) {
        return false;
    }

    @Override
    public boolean lookForProjectsInDirectory() {
        return false;
    }

    @Override
    public boolean canImportProjectAfterwards() {
        return false;
    }

    @Override
    public @Nullable Object openProjectAsync(@NotNull VirtualFile dir,
                                             @NotNull ProjectOpenOptions options,
                                             @NotNull Continuation<? super Project> continuation) {
        if (IdfOpenProjectSettings.isInterceptionEnabled() && !isCommandLineWithoutDialog()) {
            IdfOpenProjectConfig config = showDialog(dir);
            if (config != null) {
                ApplicationManager.getApplication()
                        .getService(IdfOpenProjectConfigService.class)
                        .put(dir.getPath(), config);
            }
        }
        ProjectOpenProcessor cmake = getCmakeProcessor();
        if (cmake == null) {
            throw new IllegalStateException("CMake project open processor is not available");
        }
        return cmake.openProjectAsync(dir, options, continuation);
    }


    private static boolean isCommandLineWithoutDialog() {
        return ApplicationManager.getApplication().isCommandLine()
                && !IdfOpenProjectSettings.isAskOnCommandLineOpen();
    }

    @Nullable
    private IdfOpenProjectConfig showDialog(VirtualFile dir) {
        try {
            Path projectDir = dir.toNioPath();
            IdfSdkconfigDefaults.ResolvedTarget resolvedTarget = IdfSdkconfigDefaults.resolve(projectDir);
            return UIUtil.invokeAndWaitIfNeeded((Computable<IdfOpenProjectConfig>) () -> {
                IdfOpenProjectDialog dialog = new IdfOpenProjectDialog(projectDir, resolvedTarget);
                if (!dialog.showAndGet()) {
                    return null;
                }
                return dialog.getConfig();
            });
        } catch (ProcessCanceledException e) {
            throw e;
        } catch (Exception e) {
            LOG.warn("Failed to show ESP-IDF open project dialog", e);
            return null;
        }
    }

    @Nullable
    private static ProjectOpenProcessor getCmakeProcessor() {
        ProjectOpenProcessor cached = cmakeProcessor;
        if (cached != null) {
            return cached;
        }
        for (ProjectOpenProcessor processor : ProjectOpenProcessor.EXTENSION_POINT_NAME.getExtensionList()) {
            if (processor instanceof CMakeProjectOpenProcessor) {
                cmakeProcessor = processor;
                return processor;
            }
        }
        return null;
    }
}
