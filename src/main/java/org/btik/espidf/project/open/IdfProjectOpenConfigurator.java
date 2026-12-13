package org.btik.espidf.project.open;

import com.intellij.notification.NotificationType;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectManagerListener;
import com.intellij.util.ui.UIUtil;
import com.jetbrains.cidr.cpp.cmake.CMakeSettings;
import com.jetbrains.cidr.cpp.cmake.workspace.CMakeWorkspace;
import com.jetbrains.cidr.cpp.toolchains.CPPToolchains;
import org.apache.commons.lang3.StringUtils;
import org.btik.espidf.service.IdfEnvironmentService;
import org.btik.espidf.service.IdfProjectConfigService;
import org.btik.espidf.util.ToolChainTool;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.List;
import java.util.Map;

import static org.btik.espidf.util.I18nMessage.$i18n;
import static org.btik.espidf.util.I18nMessage.NOTIFICATION_GROUP;

/**
 * 项目打开后立即应用向导配置。
 * <p>
 * CLion 的 CMake 打开流程会在 projectOpened 之后才 link CMake 工程，
 * 因此这里写入 profile 时，首次 configure 就会使用用户选择的工具链/Target/build 目录。
 */
public class IdfProjectOpenConfigurator implements ProjectManagerListener {

    private static final Logger LOG = Logger.getInstance(IdfProjectOpenConfigurator.class);

    @Override
    public void projectOpened(@NotNull Project project) {
        String basePath = project.getBasePath();
        if (basePath == null) {
            return;
        }
        IdfOpenProjectConfig config = ApplicationManager.getApplication()
                .getService(IdfOpenProjectConfigService.class)
                .remove(basePath);
        if (config == null) {
            return;
        }
        try {
            UIUtil.invokeAndWaitIfNeeded(() -> apply(project, config));
        } catch (Exception e) {
            LOG.warn("Failed to schedule ESP-IDF open project configuration", e);
        }
    }

    private void apply(Project project, IdfOpenProjectConfig config) {
        try {
            CPPToolchains.Toolchain toolchain = ToolChainTool.findToolchainByEnvFile(config.getEnvFile());
            if (toolchain == null) {
                toolchain = ToolChainTool.newEnvToolChain(config.getEnvFile(), config.getToolchainName());
            }
            if (toolchain == null) {
                notifyFailed(project, "toolchain not found: " + config.getEnvFile());
                return;
            }

            Map<String, String> env = config.getEnv();
            if (env != null && !env.isEmpty()) {
                project.getService(IdfEnvironmentService.class).setCache(toolchain, env);
            }

            CMakeSettings settings = CMakeSettings.getInstance(project);
            List<CMakeSettings.Profile> profiles = settings.getProfiles();
            CMakeSettings.Profile base = profiles.isEmpty()
                    ? new CMakeSettings.Profile(config.getProfileName())
                    : profiles.get(0);
            String options = StringUtils.defaultString(base.getGenerationOptions());
            if (config.isAppendTargetFlag() && StringUtils.isNotEmpty(config.getTarget())) {
                options = CMakeSettings.insertSubFlag(options, "-DIDF_TARGET", config.getTarget());
            }
            CMakeSettings.Profile idfProfile = base
                    .withName(config.getProfileName())
                    .withToolchainName(toolchain.getName())
                    .withGenerationDir(new File(config.getBuildDir()))
                    .withGenerationOptions(options);
            settings.setProfiles(List.of(idfProfile));

            project.getService(IdfProjectConfigService.class).updateProfile(config.getProfileName());
            IdfDebugRunConfigCreator.create(project, config.getTarget(), config.getBuildDir(),
                    config.getProfileName());

            CMakeWorkspace workspace = CMakeWorkspace.getInstance(project);
            if (workspace.isLinked()) {
                workspace.cancelActiveReload();
                workspace.scheduleReload();
            }
        } catch (Exception e) {
            LOG.warn("Failed to apply ESP-IDF open project configuration", e);
            notifyFailed(project, String.valueOf(e.getMessage()));
        }
    }

    private static void notifyFailed(Project project, String message) {
        NOTIFICATION_GROUP.createNotification(
                $i18n("idf.open.project.config.failed"),
                message,
                NotificationType.ERROR).notify(project);
    }
}
