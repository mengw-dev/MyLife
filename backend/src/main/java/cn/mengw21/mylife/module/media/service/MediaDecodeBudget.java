package cn.mengw21.mylife.module.media.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** 上传会完整解码首帧；缩略图会先降采样。限制整个实例同时驻留的解码缓冲。 */
@Component
public class MediaDecodeBudget {

    public static final long MAX_PIXELS = 20_000_000L;
    private static final int CAPACITY = 4;
    private final Semaphore permits = new Semaphore(CAPACITY, true);

    public Lease acquireUpload() {
        return acquire(CAPACITY);
    }

    public Lease acquireThumbnail() {
        return acquire(1);
    }

    private Lease acquire(int weight) {
        try {
            if (permits.tryAcquire(weight, 3, TimeUnit.SECONDS)) {
                return () -> permits.release(weight);
            }
        } catch (InterruptedException cause) {
            Thread.currentThread().interrupt();
        }
        throw new BusinessException(ApiResponse.CONFLICT, "正在处理其他照片，请稍后重试");
    }

    public interface Lease extends AutoCloseable {
        @Override
        void close();
    }
}
