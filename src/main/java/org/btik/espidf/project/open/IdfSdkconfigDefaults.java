package org.btik.espidf.project.open;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 读取 sdkconfig / sdkconfig.defaults 中的 CONFIG_IDF_TARGET。
 * <p>
 * 与 ESP-IDF {@code tools/cmake/targets.cmake} 的猜测顺序保持一致：
 * 根 {@code sdkconfig} 优先于 {@code sdkconfig.defaults}。
 * {@code sdkconfig.defaults.<target>} 是 target 确定后才合并的附加配置，不参与推断。
 */
public final class IdfSdkconfigDefaults {

    private static final Pattern TARGET_PATTERN = Pattern.compile(
            "(?m)^[ \\t]*CONFIG_IDF_TARGET[ \\t]*=[ \\t]*\"?([A-Za-z0-9_]+)\"?[ \\t]*\\r?$");

    /** 替换 defaults 中的 target 行，保留缩进和原有的引号风格。 */
    private static final Pattern TARGET_LINE_PATTERN = Pattern.compile(
            "(?m)^([ \\t]*)CONFIG_IDF_TARGET[ \\t]*=[ \\t]*(\")?[^\\r\\n]*$");

    public static final String SDKCONFIG = "sdkconfig";
    public static final String SDKCONFIG_DEFAULTS = "sdkconfig.defaults";

    public record ResolvedTarget(@Nullable String target, @Nullable Path source, boolean fromSdkconfig) {
        public boolean found() {
            return target != null && !target.isEmpty();
        }

        public boolean fromDefaults() {
            return found() && !fromSdkconfig;
        }
    }

    private IdfSdkconfigDefaults() {
    }

    public static ResolvedTarget resolve(@Nullable Path projectDir) {
        if (projectDir == null) {
            return new ResolvedTarget(null, null, false);
        }
        Path sdkconfig = projectDir.resolve(SDKCONFIG);
        String target = readTarget(sdkconfig);
        if (target != null) {
            return new ResolvedTarget(target, sdkconfig, true);
        }
        Path defaults = projectDir.resolve(SDKCONFIG_DEFAULTS);
        target = readTarget(defaults);
        if (target != null) {
            return new ResolvedTarget(target, defaults, false);
        }
        return new ResolvedTarget(null, null, false);
    }

    @Nullable
    private static String readTarget(Path file) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            Matcher matcher = TARGET_PATTERN.matcher(text);
            if (matcher.find()) {
                return matcher.group(1);
            }
        } catch (IOException ignored) {
            // 读不到就当作未配置，交给 UI 默认值处理
        }
        return null;
    }

    /**
     * 把 {@code sdkconfig.defaults} 中的 CONFIG_IDF_TARGET 改为指定值，其余内容保持不变。
     * 文件不存在时创建；文件中没有该行时追加到末尾。
     */
    public static void rewriteTarget(Path defaultsFile, String target) throws IOException {
        String text = Files.isRegularFile(defaultsFile)
                ? Files.readString(defaultsFile, StandardCharsets.UTF_8)
                : "";
        Matcher matcher = TARGET_LINE_PATTERN.matcher(text);
        String replacement;
        if (matcher.find()) {
            String indent = matcher.group(1);
            String quote = matcher.group(2) == null ? "" : "\"";
            replacement = indent + "CONFIG_IDF_TARGET=" + quote + target + quote;
            StringBuffer buffer = new StringBuffer();
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(replacement));
            matcher.appendTail(buffer);
            text = buffer.toString();
        } else {
            if (!text.isEmpty() && !text.endsWith("\n")) {
                text += System.lineSeparator();
            }
            text += "CONFIG_IDF_TARGET=\"" + target + "\"" + System.lineSeparator();
        }
        Files.writeString(defaultsFile, text, StandardCharsets.UTF_8);
    }
}
