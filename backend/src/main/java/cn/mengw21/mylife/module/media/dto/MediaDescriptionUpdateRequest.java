package cn.mengw21.mylife.module.media.dto;

import jakarta.validation.constraints.Size;

public record MediaDescriptionUpdateRequest(
    @Size(max = 500, message = "照片描述最长 500 字")
    String description
) {
}
