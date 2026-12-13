package org.btik.espidf.project.open;

import com.intellij.execution.RunManager;
import com.intellij.execution.RunnerAndConfigurationSettings;
import com.intellij.execution.configurations.ConfigurationFactory;
import com.intellij.execution.configurations.ConfigurationTypeUtil;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import org.btik.espidf.run.config.EspIdfDebugRunConfig;
import org.btik.espidf.run.config.EspIdfRunConfigType;
import org.btik.espidf.run.config.gdbinit.EspIdfGdbInitDebugRunConfigFactory;
import org.btik.espidf.run.config.gdbinit.GdbSymbolsPathBox;
import org.btik.espidf.run.config.model.GdbInitDebugConfigModel;
import org.btik.espidf.service.IdfProjectConfigService;
import org.btik.espidf.service.IdfSysConfService;

import static org.btik.espidf.util.I18nMessage.$i18n;

/**
 * 为 ESP-IDF CMake profile 创建默认的 GDB 调试配置。
 * 新建项目和打开已有项目共用，避免复制一份相同的配置逻辑。
 */
public final class IdfDebugRunConfigCreator {

    private IdfDebugRunConfigCreator() {
    }

    public static void create(Project project, String idfTarget, String buildDir, String profileName) {
        RunManager instance = RunManager.getInstance(project);
        ConfigurationFactory[] configurationFactories = ConfigurationTypeUtil
                .findConfigurationType(EspIdfRunConfigType.class).getConfigurationFactories();
        ConfigurationFactory configurationFactory = configurationFactories[0];
        if (!(configurationFactory instanceof EspIdfGdbInitDebugRunConfigFactory)) {
            return;
        }
        RunnerAndConfigurationSettings idfDebug = instance.createConfiguration(
                $i18n("esp.idf.debug.type"), configurationFactory);
        if (!(idfDebug.getConfiguration() instanceof EspIdfDebugRunConfig<?>)) {
            return;
        }

        @SuppressWarnings("unchecked")
        EspIdfDebugRunConfig<GdbInitDebugConfigModel> espIdfDebugRunConfig =
                (EspIdfDebugRunConfig<GdbInitDebugConfigModel>) idfDebug.getConfiguration();
        GdbInitDebugConfigModel debugConfigModel = new GdbInitDebugConfigModel();
        espIdfDebugRunConfig.setConfigDataModel(debugConfigModel);
        debugConfigModel.setBuildDir(buildDir);
        debugConfigModel.setPath(buildDir + GdbSymbolsPathBox.GDB_INIT_PATH_IN_BUILD);
        IdfSysConfService idfSysConfService = ApplicationManager.getApplication()
                .getService(IdfSysConfService.class);
        debugConfigModel.setGdbExe(idfSysConfService.getGdbExecutable(idfTarget));
        instance.addConfiguration(idfDebug);
        instance.setSelectedConfiguration(idfDebug);

        project.getService(IdfProjectConfigService.class).updateProfile(profileName);
    }
}
