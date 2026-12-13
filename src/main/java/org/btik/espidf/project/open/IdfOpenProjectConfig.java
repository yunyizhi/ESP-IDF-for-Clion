package org.btik.espidf.project.open;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * 向导中收集、等待 projectOpened 时生效的配置。
 */
public final class IdfOpenProjectConfig {

    public static final String DEFAULT_PROFILE_NAME = "idf";
    public static final String DEFAULT_BUILD_DIR = "build";

    private final String basePath;
    private final String envFile;
    private final String toolchainName;
    private final String target;
    private final String buildDir;
    private final String profileName;
    private final boolean appendTargetFlag;
    private final Map<String, String> env;
    private final long createdAt;

    public IdfOpenProjectConfig(@NotNull String basePath,
                                @NotNull String envFile,
                                @NotNull String toolchainName,
                                @NotNull String target,
                                @NotNull String buildDir,
                                @NotNull String profileName,
                                boolean appendTargetFlag,
                                @Nullable Map<String, String> env) {
        this.basePath = basePath;
        this.envFile = envFile;
        this.toolchainName = toolchainName;
        this.target = target;
        this.buildDir = buildDir;
        this.profileName = profileName;
        this.appendTargetFlag = appendTargetFlag;
        this.env = env;
        this.createdAt = System.currentTimeMillis();
    }

    public String getBasePath() {
        return basePath;
    }

    public String getEnvFile() {
        return envFile;
    }

    public String getToolchainName() {
        return toolchainName;
    }

    public String getTarget() {
        return target;
    }

    public String getBuildDir() {
        return buildDir;
    }

    public String getProfileName() {
        return profileName;
    }

    /**
     * true 表示需要在 CMake profile 的 generation options 中追加 {@code -DIDF_TARGET}。
     * target 已经由根 sdkconfig 或（改写后的）sdkconfig.defaults 固定时为 false。
     */
    public boolean isAppendTargetFlag() {
        return appendTargetFlag;
    }

    public Map<String, String> getEnv() {
        return env;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
