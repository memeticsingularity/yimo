package com.yimo.wiki.domain;

import java.util.List;

/**
 * 一个「东西」：产物、材料、建筑物（工作站）都算 item。
 *
 * @param id          稳定标识，前端与配方都引用它，改动会导致现有配方失联
 * @param name        中文名
 * @param englishName 英文名，便于对照 wiki
 * @param category    分类，例如 incense / material / building / station
 * @param tier        层级，数字越大越后期，用于排序与视觉分级
 * @param icon        图标（emoji 或前端约定的图标 key）
 * @param source      获取方式：craft / gather / drop / shop / quest
 * @param tags        自由标签，例如 家园、调香、限时
 * @param description 说明
 */
public record Item(
        String id,
        String name,
        String englishName,
        String category,
        Integer tier,
        String icon,
        String source,
        List<String> tags,
        String description
) {

    /** 补齐默认值，保证下游不必到处判空。 */
    public Item normalized() {
        return new Item(
                id,
                name == null ? id : name,
                englishName,
                category == null ? "misc" : category,
                tier == null ? 1 : tier,
                icon == null ? "❔" : icon,
                source == null ? "craft" : source,
                tags == null ? List.of() : List.copyOf(tags),
                description
        );
    }
}
