package org.btik.espidf.project.open;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.util.Computable;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 纯文件判定：是不是 ESP-IDF 的 CMake 工程、是否已经由 CMake 配置过。
 * <p>
 * 这里不做任何递归扫描，也不访问 CMake 插件的内部状态，保证可以在打开目录早期安全调用。
 */
public final class IdfProjectOpenDetector {

    private static final long MAX_TEXT_SIZE = 64 * 1024;

    private static final Pattern INCLUDE_PROJECT_CMAKE = Pattern.compile(
            "(?i)include\\s*\\(\\s*\\$(?:ENV\\{IDF_PATH\\}|\\{IDF_PATH\\})[^)]*project\\.cmake");
    private static final Pattern IDF_BUILD_PROCESS = Pattern.compile(
            "(?i)\\bidf_build_process\\s*\\(");
    private static final Pattern IDF_COMPONENT_REGISTER = Pattern.compile(
            "(?i)\\bidf_component_register\\s*\\(");

    private static final Pattern CMAKE_PROFILE_OPTION = Pattern.compile(
            "<option[^>]*name=\"cmakeProfile\"[^>]*value=\"[^\"]+\"");

    private IdfProjectOpenDetector() {
    }

    public static boolean isIdfProject(@Nullable VirtualFile dir) {
        if (dir == null || !dir.isDirectory()) {
            return false;
        }
        VirtualFile cmakeLists = dir.findChild("CMakeLists.txt");
        if (cmakeLists == null || cmakeLists.isDirectory()) {
            return false;
        }
        String text = readText(cmakeLists);
        return text != null && containsIdfFeature(text);
    }

    public static boolean isIdfProject(@Nullable Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return false;
        }
        Path cmakeLists = dir.resolve("CMakeLists.txt");
        if (!Files.isRegularFile(cmakeLists)) {
            return false;
        }
        String text = readText(cmakeLists);
        return text != null && containsIdfFeature(text);
    }

    private static boolean containsIdfFeature(String text) {
        return INCLUDE_PROJECT_CMAKE.matcher(text).find()
                || IDF_BUILD_PROCESS.matcher(text).find()
                || IDF_COMPONENT_REGISTER.matcher(text).find();
    }

    public static boolean isAlreadyConfigured(@Nullable VirtualFile dir) {
        if (dir == null || !dir.isDirectory()) {
            return false;
        }
        VirtualFile ideaDir = dir.findChild(".idea");
        if (ideaDir != null) {
            VirtualFile cmakeXml = ideaDir.findChild("cmake.xml");
            if (cmakeXml != null && !cmakeXml.isDirectory()) {
                String text = readText(cmakeXml);
                if (text != null && text.contains("<profile")) {
                    return true;
                }
            }
            VirtualFile idfSettings = ideaDir.findChild("espidf_settings.xml");
            if (idfSettings != null && !idfSettings.isDirectory()) {
                String text = readText(idfSettings);
                if (text != null && CMAKE_PROFILE_OPTION.matcher(text).find()) {
                    return true;
                }
            }
        }
        VirtualFile buildDir = dir.findChild("build");
        return buildDir != null && buildDir.isDirectory()
                && buildDir.findChild("CMakeCache.txt") != null;
    }

    public static boolean isAlreadyConfigured(@Nullable Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return false;
        }
        Path ideaDir = dir.resolve(".idea");
        Path cmakeXml = ideaDir.resolve("cmake.xml");
        if (Files.isRegularFile(cmakeXml)) {
            String text = readText(cmakeXml);
            if (text != null && text.contains("<profile")) {
                return true;
            }
        }
        Path idfSettings = ideaDir.resolve("espidf_settings.xml");
        if (Files.isRegularFile(idfSettings)) {
            String text = readText(idfSettings);
            if (text != null && CMAKE_PROFILE_OPTION.matcher(text).find()) {
                return true;
            }
        }
        return Files.isRegularFile(dir.resolve("build").resolve("CMakeCache.txt"));
    }

    public static boolean isProjectAlreadyOpen(@Nullable Path dir) {
        if (dir == null) {
            return false;
        }
        List<Project> openProjects = List.of(ProjectManager.getInstance().getOpenProjects());
        for (Project project : openProjects) {
            String basePath = project.getBasePath();
            if (basePath != null && dir.toAbsolutePath().normalize()
                    .equals(Path.of(basePath).toAbsolutePath().normalize())) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private static String readText(VirtualFile file) {
        try {
            return ApplicationManager.getApplication().runReadAction((Computable<String>) () -> {
                try {
                    return VfsUtilCore.loadText(file, (int) MAX_TEXT_SIZE);
                } catch (IOException e) {
                    return null;
                }
            });
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private static String readText(Path file) {
        try {
            if (Files.size(file) > MAX_TEXT_SIZE) {
                return null;
            }
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
