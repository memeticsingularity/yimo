package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.MetaDto;
import com.yimo.wiki.domain.GameData;

/** 把 {@link GameData} 快照组装成 {@link MetaDto}，供 meta 与 reload 两个接口共用。 */
final class MetaView {

    private MetaView() {
    }

    static MetaDto toMeta(GameData data) {
        var stations = data.stations().stream()
                .map(station -> {
                    String unlock = station.levels().stream()
                            .reduce((a, b) -> b)
                            .map(l -> l.unlockText())
                            .orElse(null);
                    return new MetaDto.StationViewDto(
                            station.id(), station.name(), station.icon(), station.description(), unlock,
                            data.isCraftable(station.id()));
                })
                .toList();
        return new MetaDto(
                data.version(),
                data.updatedAt(),
                data.loadedAt(),
                data.items().size(),
                data.recipes().size(),
                data.stations().size(),
                data.categories().stream().toList(),
                data.sourceKinds().stream().toList(),
                stations,
                data.dataSources(),
                data.warnings()
        );
    }
}
