package cn.mengw21.mylife.module.timeline.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.module.timeline.service.RecordQueryService;
import cn.mengw21.mylife.module.timeline.vo.TimelineLibraryItemVO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/search")
public class RecordSearchController {
    private final RecordQueryService records;

    @GetMapping
    public ApiResponse<PageResponse<TimelineLibraryItemVO>> search(
        @RequestParam @Size(max = 100) String q,
        @RequestParam(required = false) String types,
        @RequestParam(required = false) @Positive Long stageId,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        @RequestParam(defaultValue = "1") @Min(1) int page,
        @RequestParam(defaultValue = "10") @Min(1) @Max(100) int pageSize
    ) {
        return ApiResponse.success(records.searchRecords(types, q.strip(), stageId, from, to, page, pageSize));
    }
}
