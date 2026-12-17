package cn.mengw21.mylife.module.timeline.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.util.List;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record PageIndexVO(
    List<LocalDate> dates,
    List<LocalDate> matchingDates
) {
}
