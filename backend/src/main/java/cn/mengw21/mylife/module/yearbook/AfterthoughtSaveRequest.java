package cn.mengw21.mylife.module.yearbook;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AfterthoughtSaveRequest(
    @NotBlank @Size(max = 2000) String content
) {
}
