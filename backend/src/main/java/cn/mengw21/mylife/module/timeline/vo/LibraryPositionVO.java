package cn.mengw21.mylife.module.timeline.vo;

import java.time.LocalDate;

public record LibraryPositionVO(
    long offset,
    long count,
    LocalDate previousDate,
    LocalDate nextDate
) {
}
