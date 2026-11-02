package com.yimo.wiki;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 伊莫（Aniimo）产物依赖图鉴后端入口。
 *
 * <p>后端只负责「数据 + 图算法 + 接口」三件事：数据以 JSON 编排在 backend/data 下，
 * 启动时装载为内存有向图，前端通过 REST 接口问「做某个产物需要哪些东西」。</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class YimoWikiApplication {

    public static void main(String[] args) {
        SpringApplication.run(YimoWikiApplication.class, args);
    }
}
