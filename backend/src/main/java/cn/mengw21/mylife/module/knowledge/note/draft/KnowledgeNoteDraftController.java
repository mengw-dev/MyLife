package cn.mengw21.mylife.module.knowledge.note.draft;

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
@RequestMapping("/api/v1/knowledge/note-drafts")
public class KnowledgeNoteDraftController {
    private final KnowledgeNoteDraftService drafts;

    @GetMapping
    public ApiResponse<List<KnowledgeNoteDraftService.DraftSummary>> list() {
        return ApiResponse.success(drafts.list());
    }

    @GetMapping("/{key}")
    public ApiResponse<KnowledgeNoteDraftService.DraftSnapshot> get(
        @PathVariable @Pattern(regexp = KnowledgeNoteDraftService.KEY_PATTERN) String key
    ) {
        return ApiResponse.success(drafts.get(key));
    }

    @PutMapping("/{key}")
    public ApiResponse<KnowledgeNoteDraftService.DraftSnapshot> save(
        @PathVariable @Pattern(regexp = KnowledgeNoteDraftService.KEY_PATTERN) String key,
        @Valid @RequestBody SaveDraftRequest request
    ) {
        return ApiResponse.success(drafts.save(key, request.expectedRevision(), request.fields()));
    }

    @DeleteMapping("/{key}")
    public ApiResponse<KnowledgeNoteDraftService.DraftSnapshot> discard(
        @PathVariable @Pattern(regexp = KnowledgeNoteDraftService.KEY_PATTERN) String key,
        @RequestParam @PositiveOrZero long expectedRevision
    ) {
        return ApiResponse.success(drafts.discard(key, expectedRevision));
    }

    public record SaveDraftRequest(
        @NotNull @PositiveOrZero Long expectedRevision,
        @NotNull @Valid KnowledgeNoteDraftFields fields
    ) { }
}
