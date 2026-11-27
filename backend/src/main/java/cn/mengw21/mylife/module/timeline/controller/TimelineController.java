package cn.mengw21.mylife.module.timeline.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.timeline.service.TimelineService;
import cn.mengw21.mylife.module.timeline.vo.TimelineBoundsVO;
import cn.mengw21.mylife.module.timeline.vo.TimelineLibraryItemVO;
import cn.mengw21.mylife.module.timeline.vo.day.TimelineDayDetailVO;
import cn.mengw21.mylife.module.timeline.vo.day.TimelineDayOverviewVO;
import cn.mengw21.mylife.module.timeline.vo.year.TimelineYearDetailVO;
import cn.mengw21.mylife.module.timeline.vo.year.TimelineYearOverviewVO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/timeline")
public class TimelineController {
    private final TimelineService service;

    @GetMapping("/records")
    public ApiResponse<PageResponse<TimelineLibraryItemVO>> records(
        @RequestParam(required = false) String types,
        @RequestParam(defaultValue = "") @jakarta.validation.constraints.Size(max = 200) String q,
        @RequestParam(defaultValue = "1") @Min(1) int page,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize) {
        return ApiResponse.success(service.listLibraryRecords(types, q.strip(), page, pageSize));
    }

    @GetMapping("/bounds")
    public ApiResponse<TimelineBoundsVO> bounds(@RequestParam(required = false) String types) {
        return ApiResponse.success(service.getNavigationBounds(types));
    }

    @GetMapping("/years")
    public ApiResponse<List<TimelineYearOverviewVO>> years(
        @RequestParam(required = false) @Min(1000) @Max(9999) Integer fromYear,
        @RequestParam(required = false) @Min(1000) @Max(9999) Integer toYear,
        @RequestParam(required = false) String types) {
        return ApiResponse.success(service.listYearOverviews(fromYear, toYear, types));
    }

    @GetMapping("/years/{year}")
    public ApiResponse<TimelineYearDetailVO> year(
        @PathVariable @Min(1000) @Max(9999) int year,
        @RequestParam(required = false) String types,
        @RequestParam(defaultValue = "1") @Min(1) long eventPage,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int eventPageSize
    ) {
        return ApiResponse.success(service.getYearDetail(year, types, eventPage, eventPageSize));
    }

    @GetMapping("/months/{year}/{month}")
    public ApiResponse<List<TimelineDayOverviewVO>> month(
        @PathVariable @Min(1000) @Max(9999) int year,
        @PathVariable @Min(1) @Max(12) int month,
        @RequestParam(required = false) String types
    ) {
        return ApiResponse.success(service.listMonthDayOverviews(year, month, types));
    }

    @GetMapping("/days/{date}")
    public ApiResponse<TimelineDayDetailVO> day(
        @PathVariable String date,
        @RequestParam(required = false) String types,
        @RequestParam(defaultValue = "1") @Min(1) long diaryPage,
        @RequestParam(defaultValue = "1") @Min(1) long studyPage,
        @RequestParam(defaultValue = "1") @Min(1) long eventPage,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize
    ) {
        LocalDate day;
        try {
            if (!date.matches("[1-9][0-9]{3}-[0-9]{2}-[0-9]{2}")) {
                throw new DateTimeParseException("Invalid business date", date, 0);
            }
            day = LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "日期格式或日期值无效");
        }
        return ApiResponse.success(service.getDayDetail(day, types, diaryPage, studyPage, eventPage, pageSize));
    }
}
