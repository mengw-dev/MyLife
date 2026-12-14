package cn.mengw21.mylife.module.yearbook;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record CoverDetailVO(
    CoverVO cover,
    Integer firstYear,
    Integer lastYear
) {
}
