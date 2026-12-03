package cn.mengw21.mylife.common.util;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;

public final class RecordVersions {

    private RecordVersions() {
    }

    public static long nextVersion(Long currentVersion, Long expectedVersion) {
        if (expectedVersion == null) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请提交打开记录时的版本");
        }
        if (!expectedVersion.equals(currentVersion)) {
            throw conflict();
        }
        return Math.incrementExact(expectedVersion);
    }

    public static BusinessException conflict() {
        return new BusinessException(ApiResponse.RECORD_VERSION_CONFLICT, "记录已更新，请核对已保存的版本");
    }
}
