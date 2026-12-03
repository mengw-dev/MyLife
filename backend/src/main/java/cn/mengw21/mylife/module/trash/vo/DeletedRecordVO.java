package cn.mengw21.mylife.module.trash.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record DeletedRecordVO(
    @JsonSerialize(using = ToStringSerializer.class)
    Long id,
    String recordType,
    String title,
    LocalDateTime deletedAt,
    LocalDateTime expiresAt
) {
}
