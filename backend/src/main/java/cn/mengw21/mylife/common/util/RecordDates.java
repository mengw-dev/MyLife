package cn.mengw21.mylife.common.util;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;

import java.time.LocalDate;

public final class RecordDates {
    private RecordDates() {}

    public static void validateRange(LocalDate from, LocalDate to) {
        if (isOutsideSupportedYears(from)
            || isOutsideSupportedYears(to)
            || (from != null && to != null && from.isAfter(to))) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "日期范围无效");
        }
    }

    private static boolean isOutsideSupportedYears(LocalDate date) {
        return date != null && (date.getYear() < 1000 || date.getYear() > 9999);
    }
}
