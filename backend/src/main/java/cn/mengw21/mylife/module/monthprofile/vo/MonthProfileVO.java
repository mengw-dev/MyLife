package cn.mengw21.mylife.module.monthprofile.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

public record MonthProfileVO(
    int year,
    int month,
    @JsonInclude(JsonInclude.Include.ALWAYS) String title
) {
}
