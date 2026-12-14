package cn.mengw21.mylife.module.yearprofile.dto;

import cn.mengw21.mylife.module.yearprofile.highlight.YearHighlightSaveRequest;
import cn.mengw21.mylife.module.yearprofile.highlight.YearHighlights;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.List;

/**
 * 创建 / 修改年度资料请求
 *
 * @param title        年度标题
 * @param summary      年度简介
 * @param coverMediaId 代表照片 ID，可空
 */
@Schema(description = "创建 / 修改年度资料请求")
public record YearProfileSaveRequest(

    @Schema(description = "年度标题", example = "技术探索与成长")
    @Size(max = 120, message = "年度标题最长 120 字")
    String title,

    @Schema(description = "年度简介", example = "这一年开始系统学习 Java。")
    @Size(max = 10000, message = "年度简介最长 10000 字")
    String summary,

    @Schema(description = "代表照片 ID", example = "100")
    Long coverMediaId,
    @PositiveOrZero Long expectedVersion,
    @Size(max = YearHighlights.MAX_ITEMS, message = "年度精选最多 {max} 项")
    List<@NotNull @Valid YearHighlightSaveRequest> highlights
) {
    public YearProfileSaveRequest(String title, String summary, Long coverMediaId) {
        this(title, summary, coverMediaId, null, null);
    }
}
