package cn.mengw21.mylife.module.diary.draft;

import cn.mengw21.mylife.common.api.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/diary-drafts")
public class DiaryDraftController {

    private final DiaryDraftService service;

    @GetMapping
    public ApiResponse<List<DiaryDraftService.DraftSummary>> list() {
        return ApiResponse.success(service.list());
    }

    @GetMapping("/{key}")
    public ApiResponse<DiaryDraftService.DraftSnapshot> get(
        @PathVariable @Pattern(regexp = DiaryDraftService.KEY_PATTERN) String key
    ) {
        return ApiResponse.success(service.get(key));
    }

    @PutMapping("/{key}")
    public ApiResponse<DiaryDraftService.DraftSnapshot> save(
        @PathVariable @Pattern(regexp = DiaryDraftService.KEY_PATTERN) String key,
        @Valid @RequestBody SaveDraftRequest request
    ) {
        return ApiResponse.success(service.save(key, request.expectedRevision(), request.fields()));
    }

    @DeleteMapping("/{key}")
    public ApiResponse<DiaryDraftService.DraftSnapshot> discard(
        @PathVariable @Pattern(regexp = DiaryDraftService.KEY_PATTERN) String key,
        @RequestParam @PositiveOrZero long expectedRevision
    ) {
        return ApiResponse.success(service.discard(key, expectedRevision));
    }

    public record SaveDraftRequest(
        @NotNull @PositiveOrZero Long expectedRevision,
        @NotNull @Valid DiaryDraftFields fields
    ) {
    }
}
