package cn.mengw21.mylife.module.monthprofile.dto;

import jakarta.validation.constraints.Size;

public record MonthProfileSaveRequest(
    @Size(max = 120, message = "月度标题最长 120 字")
    String title
) {
}
