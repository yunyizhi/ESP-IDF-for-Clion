package org.btik.espidf.project.open;

import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * application 级待生效配置。向导确认后登记，projectOpened 消费后立即移除。
 */
public class IdfOpenProjectConfigService {

    /** 弹窗后长时间没有对应项目打开时丢弃，避免残留配置影响后续打开。 */
    private static final long EXPIRY_MS = 10 * 60 * 1000L;

    private final Map<String, IdfOpenProjectConfig> pending = new ConcurrentHashMap<>();

    public void put(@Nullable String basePath, IdfOpenProjectConfig config) {
        if (basePath == null || config == null) {
            return;
        }
        long now = System.currentTimeMillis();
        pending.entrySet().removeIf(entry -> now - entry.getValue().getCreatedAt() > EXPIRY_MS);
        pending.put(normalize(basePath), config);
    }

    @Nullable
    public IdfOpenProjectConfig remove(@Nullable String basePath) {
        if (basePath == null) {
            return null;
        }
        IdfOpenProjectConfig config = pending.remove(normalize(basePath));
        if (config == null) {
            return null;
        }
        if (System.currentTimeMillis() - config.getCreatedAt() > EXPIRY_MS) {
            return null;
        }
        return config;
    }

    public static String normalize(String basePath) {
        try {
            return Path.of(basePath).toRealPath().toString();
        } catch (Exception e) {
            return Path.of(basePath).toAbsolutePath().normalize().toString();
        }
    }
}
