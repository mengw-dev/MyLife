package cn.mengw21.mylife.module.yearbook;

import cn.mengw21.mylife.common.api.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/yearbook")
public class YearbookController {
    private final YearbookService service;

    @GetMapping("/cover")
    public ApiResponse<CoverDetailVO> cover() {
        return ApiResponse.success(service.getCover());
    }

    @PutMapping("/cover")
    public ApiResponse<CoverVO> saveCover(@Valid @RequestBody CoverSaveRequest request) {
        return ApiResponse.success(service.saveCover(request));
    }

    @GetMapping("/memories")
    public ApiResponse<List<LocalDate>> memoryDates(
        @RequestParam(defaultValue = "false") boolean random,
        @RequestParam(required = false) LocalDate previous
    ) {
        return ApiResponse.success(service.memoryDates(random, previous));
    }

    @GetMapping("/photos/{mediaId}/entries")
    public ApiResponse<List<YearbookEntryVO>> photoEntries(@PathVariable @Positive long mediaId) {
        return ApiResponse.success(service.photoEntries(mediaId));
    }

    @GetMapping("/bookmarks")
    public ApiResponse<List<YearbookEntryVO>> bookmarks() {
        return ApiResponse.success(service.bookmarks());
    }

    @PutMapping("/bookmarks/{type}/{id}")
    public ApiResponse<Void> bookmark(
        @PathVariable String type,
        @PathVariable @Positive long id,
        @RequestParam boolean folded
    ) {
        service.setBookmark(type, id, folded);
        return ApiResponse.success(null);
    }

    @GetMapping("/diaries/{diaryId}/afterthoughts")
    public ApiResponse<List<AfterthoughtVO>> list(@PathVariable @Positive long diaryId) {
        return ApiResponse.success(service.afterthoughts(diaryId));
    }

    @PutMapping("/diaries/{diaryId}/afterthoughts/{key}")
    public ApiResponse<List<AfterthoughtVO>> append(
        @PathVariable @Positive long diaryId,
        @PathVariable UUID key,
        @Valid @RequestBody AfterthoughtSaveRequest request
    ) {
        return ApiResponse.success(service.append(diaryId, key, request.content()));
    }

    @DeleteMapping("/diaries/{diaryId}/afterthoughts/{id}")
    public ApiResponse<Void> remove(@PathVariable @Positive long diaryId, @PathVariable @Positive long id) {
        service.removeAfterthought(diaryId, id);
        return ApiResponse.success(null);
    }
}
