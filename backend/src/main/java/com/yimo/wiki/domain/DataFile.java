package com.yimo.wiki.domain;

import java.util.List;

/**
 * 磁盘上一个 JSON 数据文件的结构。
 *
 * <p>可以按主题拆成多个文件（items-materials.json、recipes-incense.json……），
 * 加载器会把所有文件合并成一份完整数据，因此可以边玩边补。</p>
 */
public record DataFile(
        String version,
        String updatedAt,
        List<Item> items,
        List<Recipe> recipes,
        List<Station> stations,
        List<HomeLevel> levels
) {
}
