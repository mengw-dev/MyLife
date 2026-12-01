package cn.mengw21.mylife.module.monthprofile.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record MonthProfileVO(
    int year,
    int month,
    String title,
    String summary,
    @JsonSerialize(using = ToStringSerializer.class) Long coverMediaId
) {
}
