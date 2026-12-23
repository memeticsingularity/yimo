package com.yimo.wiki.data;

import com.yimo.wiki.config.YimoProperties;
import com.yimo.wiki.support.Json;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 本地私有配置，保存在 {@code yimo.local-config-dir}（默认 {@code ./local}）的
 * {@code settings.json} 里。这个目录被 .gitignore 忽略，每个 clone 可以有自己的配置，
 * 不会进仓库。
 *
 * <p>对外通过设置资源接口读写：{@code GET / PUT /api/settings/egg-map-filters}
 * 只暴露抢蛋地图筛选条件（文件里的 {@code eggMapFilters} 键），不会把整个配置袋子
 * 返回给前端，也不会覆盖同一文件里其他设置。</p>
 */
@Service
public class LocalConfigService {

    private static final String FILE_NAME = "settings.json";

    private final YimoProperties properties;

    public LocalConfigService(YimoProperties properties) {
        this.properties = properties;
    }

    /** 读取当前本地配置；settings.json 不存在时返回空对象。 */
    public synchronized Map<String, Object> current() {
        Path file = configFile();
        if (!Files.isRegularFile(file)) {
            return new LinkedHashMap<>();
        }
        try {
            Object parsed = Json.mapper().readValue(Files.readString(file, StandardCharsets.UTF_8), Object.class);
            if (parsed == null) {
                return new LinkedHashMap<>();
            }
            if (!(parsed instanceof Map<?, ?> map)) {
                throw new DataLoadingException(FILE_NAME + " 顶层必须是 JSON 对象");
            }
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        } catch (DataLoadingException e) {
            throw e;
        } catch (Exception e) {
            throw new DataLoadingException("读取本地配置失败：" + e.getMessage(), e);
        }
    }

    /** 递归合并补丁后写回，返回合并后的完整配置。 */
    public synchronized Map<String, Object> patch(Map<String, Object> patch) {
        if (patch == null) {
            throw new IllegalArgumentException("配置补丁不能为空");
        }
        Map<String, Object> merged = current();
        deepMerge(merged, patch);
        write(merged);
        return merged;
    }

    /** 整份替换配置。 */
    public synchronized Map<String, Object> replace(Map<String, Object> config) {
        if (config == null) {
            throw new IllegalArgumentException("配置不能为空");
        }
        write(config);
        return config;
    }

    /**
     * 读取抢蛋地图筛选条件，只返回该设置资源的七个字段；
     * 文件里没有或字段缺失时用默认值补齐。
     */
    public synchronized Map<String, Object> eggMapFilters() {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("scope", "all");
        filters.put("gate", "main");
        filters.put("difficulty", "");
        filters.put("exitCat", "");
        filters.put("exitForm", "");
        filters.put("dungeon", "all");
        filters.put("boss", "all");
        Object saved = current().get("eggMapFilters");
        if (saved instanceof Map<?, ?> savedMap) {
            for (String key : filters.keySet()) {
                Object value = savedMap.get(key);
                if (value instanceof String text) {
                    filters.put(key, text);
                }
            }
        }
        return filters;
    }

    /** 整份替换抢蛋地图筛选条件，保留 settings.json 里其他设置不变。 */
    public synchronized Map<String, Object> replaceEggMapFilters(Map<String, Object> filters) {
        if (filters == null) {
            throw new IllegalArgumentException("筛选条件不能为空");
        }
        Map<String, Object> config = current();
        config.put("eggMapFilters", new LinkedHashMap<>(filters));
        write(config);
        return eggMapFilters();
    }

    private void write(Map<String, Object> config) {
        Path file = configFile();
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(FILE_NAME + ".tmp");
            String json = Json.mapper().writerWithDefaultPrettyPrinter().writeValueAsString(config)
                    + System.lineSeparator();
            // 先写临时文件再原子替换，避免写到一半被读到不完整 JSON
            Files.writeString(temp, json, StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new DataLoadingException("写入本地配置失败：" + e.getMessage(), e);
        }
    }

    @SuppressWarnings("unchecked")
    private static void deepMerge(Map<String, Object> target, Map<String, Object> patch) {
        for (Map.Entry<String, Object> entry : patch.entrySet()) {
            String key = entry.getKey();
            Object incoming = entry.getValue();
            Object existing = target.get(key);
            if (incoming instanceof Map<?, ?> incomingMap && existing instanceof Map<?, ?> existingMap) {
                Map<String, Object> mergedChild = new LinkedHashMap<>();
                for (Map.Entry<?, ?> child : existingMap.entrySet()) {
                    mergedChild.put(String.valueOf(child.getKey()), child.getValue());
                }
                Map<String, Object> patchChild = new LinkedHashMap<>();
                for (Map.Entry<?, ?> child : incomingMap.entrySet()) {
                    patchChild.put(String.valueOf(child.getKey()), child.getValue());
                }
                deepMerge(mergedChild, patchChild);
                target.put(key, mergedChild);
            } else {
                target.put(key, incoming);
            }
        }
    }

    private Path configFile() {
        return Path.of(properties.localConfigDir()).toAbsolutePath().normalize().resolve(FILE_NAME);
    }
}
