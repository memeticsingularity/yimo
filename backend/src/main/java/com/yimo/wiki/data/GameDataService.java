package com.yimo.wiki.data;

import com.yimo.wiki.domain.GameData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Service;

/**
 * 持有当前数据快照，支持热重载。
 *
 * <p>快照整体替换 + {@code volatile} 引用，读接口永远看到一份自洽的数据，
 * 不需要读写锁。</p>
 */
@Service
public class GameDataService implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(GameDataService.class);

    private final DataLoader loader;
    private volatile GameData current;

    public GameDataService(DataLoader loader) {
        this.loader = loader;
    }

    @Override
    public void afterPropertiesSet() {
        this.current = loader.load();
    }

    public GameData current() {
        GameData snapshot = current;
        if (snapshot == null) {
            throw new DataLoadingException("数据尚未装载完成");
        }
        return snapshot;
    }

    public synchronized GameData reload() {
        log.info("收到重载请求，重新装载数据……");
        GameData refreshed = loader.load();
        this.current = refreshed;
        return refreshed;
    }
}
