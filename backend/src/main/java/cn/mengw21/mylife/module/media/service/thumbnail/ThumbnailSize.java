package cn.mengw21.mylife.module.media.service.thumbnail;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;

public enum ThumbnailSize {
    SMALL(320),
    MEDIUM(960);

    private final int maxEdge;

    ThumbnailSize(int maxEdge) {
        this.maxEdge = maxEdge;
    }

    public int maxEdge() {
        return maxEdge;
    }

    public static ThumbnailSize parse(String size) {
        return switch (size) {
            case "small" -> SMALL;
            case "medium" -> MEDIUM;
            default -> throw new BusinessException(ApiResponse.PARAM_ERROR, "缩略图尺寸无效");
        };
    }
}
