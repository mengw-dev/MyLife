package cn.mengw21.mylife.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NicknameRequest(
    @NotBlank(message = "请输入昵称")
    @Size(max = 64, message = "昵称最多 64 字")
    String nickname
) {
}
