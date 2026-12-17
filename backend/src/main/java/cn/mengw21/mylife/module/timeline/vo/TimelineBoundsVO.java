package cn.mengw21.mylife.module.timeline.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record TimelineBoundsVO(
    LocalDate firstDate,
    LocalDate lastDate,
    LocalDate recentDate,
    LocalDate firstRecordDate,
    LocalDate lastRecordDate
) {
    public TimelineBoundsVO(LocalDate firstDate, LocalDate lastDate, LocalDate recentDate) {
        this(firstDate, lastDate, recentDate, null, null);
    }
}
