package cn.mengw21.mylife.module.monthprofile.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import org.apache.ibatis.annotations.AutomapConstructor;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record MonthProfileVO(
    int year,
    int month,
    String title,
    String summary,
    @JsonSerialize(using = ToStringSerializer.class) Long coverMediaId,
    Long version
) {
    @AutomapConstructor
    public MonthProfileVO(int year, int month, String title, String summary, Long coverMediaId) {
        this(year, month, title, summary, coverMediaId, null);
    }

    public MonthProfileVO withVersion(long next) {
        return new MonthProfileVO(year, month, title, summary, coverMediaId, next);
    }
}
