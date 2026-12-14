package cn.mengw21.mylife.module.timeline.vo;

import java.time.LocalDate;

public record LibraryDayMarkVO(
    String type,
    LocalDate date
) {
}
