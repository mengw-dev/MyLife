package cn.mengw21.mylife.module.monthprofile.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.module.monthprofile.dto.MonthProfileSaveRequest;
import cn.mengw21.mylife.module.monthprofile.service.MonthProfileService;
import cn.mengw21.mylife.module.monthprofile.vo.MonthProfileVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/month-profiles")
public class MonthProfileController {

    private final MonthProfileService service;

    @GetMapping("/{year}/{month}")
    public ApiResponse<MonthProfileVO> detail(
        @PathVariable @Min(1000) @Max(9999) int year,
        @PathVariable @Min(1) @Max(12) int month
    ) {
        return ApiResponse.success(service.getVisibleProfile(year, month));
    }

    @PutMapping("/{year}/{month}")
    public ApiResponse<MonthProfileVO> save(
        @PathVariable @Min(1000) @Max(9999) int year,
        @PathVariable @Min(1) @Max(12) int month,
        @Valid @RequestBody MonthProfileSaveRequest request
    ) {
        if (request.getExpectedVersion() == null) {
            request.setExpectedVersion(0L);
        }
        return ApiResponse.success(service.save(year, month, request));
    }
}
