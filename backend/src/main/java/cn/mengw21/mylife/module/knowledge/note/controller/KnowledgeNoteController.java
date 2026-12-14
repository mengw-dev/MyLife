package cn.mengw21.mylife.module.knowledge.note.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.IdVO;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.module.knowledge.note.draft.KnowledgeNoteDraftService;
import cn.mengw21.mylife.module.knowledge.note.dto.KnowledgeNoteSaveRequest;
import cn.mengw21.mylife.module.knowledge.note.service.KnowledgeNoteService;
import cn.mengw21.mylife.module.knowledge.note.vo.KnowledgeNoteOptionVO;
import cn.mengw21.mylife.module.knowledge.note.vo.KnowledgeNoteVO;
import cn.mengw21.mylife.module.study.vo.StudyRecordVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "知识笔记", description = "笔记分页 / 详情 / 创建 / 修改 / 删除 / 历史学习记录")
@Validated
@RestController
@RequestMapping("/api/v1/knowledge/notes")
@RequiredArgsConstructor
public class KnowledgeNoteController {

    private final KnowledgeNoteService noteService;
    private final KnowledgeNoteDraftService drafts;

    @Operation(summary = "笔记分页查询", description = "支持关键词、分类筛选")
    @GetMapping
    public ApiResponse<PageResponse<KnowledgeNoteVO>> page(
        @Parameter(description = "页码（从 1 开始）") @RequestParam(defaultValue = "1") @Min(1) long page,
        @Parameter(description = "每页条数（1-100）") @RequestParam(defaultValue = "20") @Min(1) @Max(100) long pageSize,
        @Parameter(description = "标题/正文关键词") @RequestParam(required = false) String keyword,
        @Parameter(description = "分类筛选") @RequestParam(required = false) Long categoryId) {
        return ApiResponse.success(noteService.page(page, pageSize, keyword, categoryId));
    }

    @Operation(summary = "分页查找可关联的笔记，不读取正文及附件")
    @GetMapping("/options")
    public ApiResponse<PageResponse<KnowledgeNoteOptionVO>> options(
        @RequestParam(defaultValue = "1") @Min(1) long page,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) long pageSize,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) @Min(1) Long id
    ) {
        return ApiResponse.success(noteService.pageOptions(page, pageSize, keyword, id));
    }

    @Operation(summary = "创建笔记")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<IdVO> create(
        @Valid @RequestBody KnowledgeNoteSaveRequest request,
        @RequestHeader(value = "X-Note-Draft-Key", required = false)
        @Pattern(regexp = KnowledgeNoteDraftService.KEY_PATTERN) String key,
        @RequestHeader(value = "X-Note-Draft-Revision", required = false) @PositiveOrZero Long revision
    ) {
        return ApiResponse.success(new IdVO(drafts.publishNew(request, key, revision)));
    }

    @Operation(summary = "笔记详情")
    @GetMapping("/{id}")
    public ApiResponse<KnowledgeNoteVO> detail(@PathVariable Long id) {
        return ApiResponse.success(noteService.getDetail(id));
    }

    @Operation(summary = "修改笔记", description = "expectedVersion 必填；版本冲突返回 409。mediaIds 完整替换照片关联")
    @PutMapping("/{id}")
    public ApiResponse<Void> update(
        @PathVariable Long id,
        @Valid @RequestBody KnowledgeNoteSaveRequest request,
        @RequestHeader(value = "X-Note-Draft-Revision", required = false) @PositiveOrZero Long revision
    ) {
        drafts.publishEdit(id, request, revision);
        return ApiResponse.success("笔记已更新", null);
    }

    @Operation(summary = "删除笔记", description = "学习记录保留并解除关联，保留原笔记标题快照")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(
        @PathVariable Long id,
        @RequestParam(required = false) @PositiveOrZero Long expectedVersion
    ) {
        noteService.delete(id, expectedVersion);
        return ApiResponse.success("笔记已删除", null);
    }

    @Operation(summary = "查看历史学习记录", description = "分页返回关联学习记录，按学习日期和 ID 倒序，保留数组响应")
    @GetMapping("/{id}/study-records")
    public ApiResponse<List<StudyRecordVO>> studyRecords(
        @PathVariable Long id,
        @RequestParam(defaultValue = "1") @Min(1) long page,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) long pageSize
    ) {
        return ApiResponse.success(noteService.listStudyRecords(id, page, pageSize));
    }
}
