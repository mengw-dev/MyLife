package cn.mengw21.mylife.module.yearbook;

import java.time.LocalDate;

public record YearbookEntryVO(
    String type,
    String id,
    LocalDate date,
    String title
) {
}
