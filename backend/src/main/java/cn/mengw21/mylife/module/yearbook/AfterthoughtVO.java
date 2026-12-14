package cn.mengw21.mylife.module.yearbook;

import java.time.LocalDate;

public record AfterthoughtVO(
    String id,
    LocalDate writtenOn,
    String content
) {
}
