package com.yimo.wiki.domain;

import java.util.List;

/**
 * 功能设施 / 组件。带等级制，每级有解锁内容与所需房车等级。
 *
 * @param id          设施 id
 * @param name        名称
 * @param icon        图标
 * @param category    三大类：原材料生产 / 功能设施 / 辅助设施；组件另计
 * @param subcategory 子类（种植 / 烹饪 / 建造 / 能源 / 车厢内部 / 升顶阁楼……）
 * @param description 说明
 * @param levels      等级列表，按 level 升序
 */
public record Station(
        String id,
        String name,
        String icon,
        String category,
        String subcategory,
        String description,
        List<StationLevel> levels
) {

    public Station normalized() {
        List<StationLevel> sortedLevels = levels == null ? List.of() : levels.stream()
                .filter(l -> l != null && l.level() != null)
                .sorted(java.util.Comparator.comparingInt(StationLevel::level))
                .toList();
        return new Station(
                id,
                name == null || name.isBlank() ? id : name,
                icon == null ? "🛠" : icon,
                category == null || category.isBlank() ? "功能设施" : category,
                subcategory,
                description,
                List.copyOf(sortedLevels)
        );
    }

    /** 该设施的最高等级。 */
    public int maxLevel() {
        return levels.isEmpty() ? 0 : levels.get(levels.size() - 1).level();
    }

    /** 查某一级；找不到返回空。 */
    public java.util.Optional<StationLevel> level(int level) {
        return levels.stream().filter(l -> l.level() == level).findFirst();
    }

    /** 该设施是否属于组件（车厢内部 / 升顶阁楼）。 */
    public boolean isComponent() {
        return "组件".equals(category);
    }
}
