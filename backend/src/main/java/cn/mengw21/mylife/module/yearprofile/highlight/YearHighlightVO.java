package cn.mengw21.mylife.module.yearprofile.highlight;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;

public record YearHighlightVO(
    String type,
    @JsonSerialize(using = ToStringSerializer.class) Long id,
    String title,
    LocalDate date
) {
}
