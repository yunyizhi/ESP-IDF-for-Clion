package org.btik.espidf.state;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.configurations.PtyCommandLine;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.NlsActions;
import org.btik.espidf.command.IdfConsoleRunProfile;
import org.btik.espidf.command.ProcessEventAdaptor;
import org.btik.espidf.icon.EspIdfIcon;
import org.btik.espidf.service.IdfEnvironmentService;
import org.btik.espidf.service.IdfProjectConfigService;
import org.btik.espidf.state.model.IdfProfileInfo;
import org.btik.espidf.util.CmdTaskManager;
import org.btik.espidf.util.EnvironmentVarUtil;
import org.btik.espidf.util.EspIdfProjectUtil;
import org.btik.espidf.util.SysConf;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.Charset;
import java.util.Map;
import java.util.Objects;

import static org.btik.espidf.util.I18nMessage.$i18n;
import static org.btik.espidf.util.OsUtil.IS_WINDOWS;

/**
 * @author lustre
 * @since 2025/7/24 15:38
 */
public class CheckBuildTypeAction extends AnAction implements DumbAware {

    private final String chipTarget;
    public final Runnable callback;

    private final boolean preview;

    public CheckBuildTypeAction(@Nullable @NlsActions.ActionText String text, @NotNull String chipTarget, boolean previewSelected, Runnable callback) {
        super(text);
        this.chipTarget = chipTarget;
        this.preview = previewSelected;
        this.callback = callback;
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {

        Project project = e.getProject();
        if (project == null) {
            return;
        }
        IdfProjectConfigService idfProjectConfigService = project.getService(IdfProjectConfigService.class);
        IdfProfileInfo currentProfileInfo = idfProjectConfigService.getSelectedIdfProfileInfo();
        if (currentProfileInfo != null && Objects.equals(currentProfileInfo.getTarget(), chipTarget)) {
            return;
        }
        String profileName = currentProfileInfo == null
                ? idfProjectConfigService.getProjectConfig().getCmakeProfile()
                : currentProfileInfo.getDisplayName();
        Map<String, String> envs = project.getService(IdfEnvironmentService.class).getEnvironments();
        String idfFullPath = EnvironmentVarUtil.findIdfFullPath(envs);
        if (EnvironmentVarUtil.checkIdfPyNotFound(idfFullPath, project)) {
            return;
        }
        PtyCommandLine commandLine = new PtyCommandLine();
        commandLine.setExePath(idfFullPath);
        commandLine.setWorkDirectory(project.getBasePath());
        commandLine.withEnvironment(envs);
        commandLine.setCharset(Charset.forName(System.getProperty("sun.jnu.encoding", "UTF-8")));
        if (preview) {
            commandLine.addParameters("--preview");
        }
        commandLine.addParameters(
                "-B", idfProjectConfigService.getCmakeBuildDir(),
                "set-target", chipTarget
        );
        if (IS_WINDOWS) {
            commandLine.withInitialColumns(SysConf.getInt("esp.idf.pyt.cmd.cols", 255));
        }
        try {
            IdfConsoleRunProfile idfConsoleRunProfile = new IdfConsoleRunProfile($i18n("idf.set.project.target"),
                    EspIdfIcon.IDF_16_16, commandLine);
            idfConsoleRunProfile.setUseOutFilter(true);
            CmdTaskManager.execute(project, idfConsoleRunProfile,
                    new ProcessEventAdaptor().withProcessTerminatedCb((event) -> {
                        if (event.getExitCode() == 0) {
                            // set-target 成功后 sdkconfig 已记录新 target，同步移除 profile 的 -DIDF_TARGET，
                            // 否则下一次 configure 会因 IDF_TARGET 与 sdkconfig 不一致而失败
                            ApplicationManager.getApplication().invokeLater(() ->
                                    EspIdfProjectUtil.removeProfileTargetFlag(project, profileName));
                        }
                        ApplicationManager.getApplication().invokeLater(callback);
                    }));
        } catch (ExecutionException exception) {
            throw new RuntimeException(exception);
        }
    }
}
