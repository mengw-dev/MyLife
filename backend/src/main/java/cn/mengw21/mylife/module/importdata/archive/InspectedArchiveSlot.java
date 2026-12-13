package cn.mengw21.mylife.module.importdata.archive;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import jakarta.annotation.PreDestroy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.util.zip.ZipFile;

/**
 * 每个实例最多保留一个已检查的只读 ZIP 句柄，不缓存解压后的大对象。
 * 这只是传输优化：确认时仍校验包、配额和目标账号。错过、换实例或重启可重新提交源文件。
 */
@Component
final class InspectedArchiveSlot {

    private static final long LIFETIME = Duration.ofMinutes(5).toNanos();
    private ZipFile file;
    private long owner;
    private String confirmation;
    private long expires;

    synchronized void keep(long userId, String key, ZipFile archive) throws IOException {
        close();
        owner = userId;
        confirmation = key;
        file = archive;
        expires = System.nanoTime() + LIFETIME;
    }

    synchronized ZipFile take(long userId, String key) throws IOException {
        expire();
        if (file == null || owner != userId || !key.equals(confirmation)) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "预检文件不在本实例，请重新提交同一份资料包");
        }
        var result = file;
        file = null;
        confirmation = null;
        return result;
    }

    @Scheduled(fixedDelay = 30000)
    synchronized void expire() throws IOException {
        if (file != null && System.nanoTime() - expires >= 0) {
            close();
        }
    }

    @PreDestroy
    synchronized void close() throws IOException {
        if (file != null) {
            file.close();
            file = null;
            confirmation = null;
        }
    }
}
