package cn.mengw21.mylife.common.util;

/** 导出和恢复共用的资料包边界，确保生成的清单能被相同版本读回。 */
public final class ArchiveLimits {
    public static final int MAX_RECORDS = 10_000;
    public static final int MAX_MANIFEST_BYTES = 64 * 1024 * 1024;
    public static final int MAX_PHOTO_BYTES = 10 * 1024 * 1024;
    public static final long MAX_ALL_PHOTO_BYTES = 256L * 1024 * 1024;

    private ArchiveLimits() {
    }
}
