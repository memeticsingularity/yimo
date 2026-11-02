package com.yimo.wiki.data;

import com.yimo.wiki.config.YimoProperties;
import com.yimo.wiki.domain.DataFile;
import com.yimo.wiki.domain.GameData;
import com.yimo.wiki.domain.Item;
import com.yimo.wiki.domain.Recipe;
import com.yimo.wiki.domain.Station;
import com.yimo.wiki.support.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * 把 JSON 数据编排成 {@link GameData}。
 *
 * <p>数据源优先级：</p>
 * <ol>
 *   <li>{@code yimo.data-dir}（默认 {@code ./data}）下的所有 {@code .json}，递归扫描 —— 改完调
 *       {@code POST /api/v1/admin/reload} 即可生效，不必重启；</li>
 *   <li>目录不存在或没有 JSON 时，回落到 jar 内 classpath 下的 data 目录。</li>
 * </ol>
 *
 * <p>每个文件的结构见 {@link DataFile}；可以按主题任意拆分多个文件，加载器会合并。</p>
 */
@Component
public class DataLoader {

    private static final Logger log = LoggerFactory.getLogger(DataLoader.class);

    private final YimoProperties properties;
    private final ResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();

    public DataLoader(YimoProperties properties) {
        this.properties = properties;
    }

    public GameData load() {
        Path dataDir = Path.of(properties.dataDir()).toAbsolutePath().normalize();
        List<ParsedFile> files = Files.isDirectory(dataDir) ? readFromFileSystem(dataDir) : List.of();
        if (files.isEmpty()) {
            log.info("数据目录 {} 下没有 JSON，回落到 classpath:/data", dataDir);
            files = readFromClasspath();
        }
        if (files.isEmpty()) {
            throw new DataLoadingException("没有找到任何数据文件，请检查 yimo.data-dir=" + dataDir);
        }

        List<Item> items = new ArrayList<>();
        List<Recipe> recipes = new ArrayList<>();
        List<Station> stations = new ArrayList<>();
        List<com.yimo.wiki.domain.HomeLevel> levels = new ArrayList<>();
        List<String> sources = new ArrayList<>();
        String version = null;
        String updatedAt = null;

        for (ParsedFile file : files) {
            sources.add(file.name());
            DataFile content = file.content();
            if (content.version() != null) {
                version = content.version();
            }
            if (content.updatedAt() != null) {
                updatedAt = content.updatedAt();
            }
            if (content.items() != null) {
                items.addAll(content.items());
            }
            if (content.recipes() != null) {
                recipes.addAll(content.recipes());
            }
            if (content.stations() != null) {
                stations.addAll(content.stations());
            }
            if (content.levels() != null) {
                levels.addAll(content.levels());
            }
            log.info("装载 {}：items={} recipes={} stations={} levels={}", file.name(),
                    content.items() == null ? 0 : content.items().size(),
                    content.recipes() == null ? 0 : content.recipes().size(),
                    content.stations() == null ? 0 : content.stations().size(),
                    content.levels() == null ? 0 : content.levels().size());
        }

        GameData data = GameData.assemble(version, updatedAt, sources, items, recipes, stations, levels);
        log.info("数据装载完成：{} 个物品 / {} 条配方 / {} 个工作站 / {} 个房车等级，{} 条告警",
                data.items().size(), data.recipes().size(), data.stations().size(),
                data.homeLevels().size(), data.warnings().size());
        data.warnings().forEach(w -> log.warn("数据告警：{}", w));
        return data;
    }

    private List<ParsedFile> readFromFileSystem(Path dir) {
        List<Path> paths;
        try (Stream<Path> walk = Files.walk(dir)) {
            paths = walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".json"))
                    .sorted(Comparator.comparing(Path::toString))
                    .toList();
        } catch (IOException e) {
            throw new DataLoadingException("扫描数据目录失败：" + dir, e);
        }
        List<ParsedFile> result = new ArrayList<>();
        for (Path path : paths) {
            try {
                String text = Files.readString(path, StandardCharsets.UTF_8);
                result.add(new ParsedFile(dir.relativize(path).toString().replace('\\', '/'), parse(text, path.toString())));
            } catch (IOException e) {
                throw new DataLoadingException("读取数据文件失败：" + path, e);
            }
        }
        return result;
    }

    private List<ParsedFile> readFromClasspath() {
        try {
            Resource[] resources = resourceResolver.getResources("classpath*:data/**/*.json");
            List<ParsedFile> result = new ArrayList<>();
            List<Resource> sorted = new ArrayList<>(List.of(resources));
            sorted.sort(Comparator.comparing(Resource::getFilename, Comparator.nullsLast(Comparator.naturalOrder())));
            for (Resource resource : sorted) {
                try (InputStream in = resource.getInputStream()) {
                    String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    result.add(new ParsedFile(resource.getFilename(), parse(text, resource.getDescription())));
                }
            }
            return result;
        } catch (IOException e) {
            throw new DataLoadingException("读取 classpath:/data 失败", e);
        }
    }

    private DataFile parse(String text, String origin) {
        try {
            return Json.mapper().readValue(text, DataFile.class);
        } catch (RuntimeException e) {
            throw new DataLoadingException("JSON 解析失败：" + origin + " -> " + e.getMessage(), e);
        }
    }

    private record ParsedFile(String name, DataFile content) {
    }
}
