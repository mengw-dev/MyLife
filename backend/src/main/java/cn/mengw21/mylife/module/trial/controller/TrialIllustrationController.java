package cn.mengw21.mylife.module.trial.controller;

import cn.mengw21.mylife.module.trial.illustration.CollegeLifeIllustrations;
import cn.mengw21.mylife.module.media.service.MediaContent;
import cn.mengw21.mylife.module.media.service.thumbnail.MediaThumbnailRenderer;
import cn.mengw21.mylife.module.media.service.thumbnail.ThumbnailSize;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/trial/illustrations")
@RequiredArgsConstructor
public class TrialIllustrationController {

    private final CollegeLifeIllustrations illustrations;
    private final MediaThumbnailRenderer thumbnails;

    @GetMapping("/{id}")
    public ResponseEntity<Resource> getContent(
        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate id,
        @RequestParam(required = false) String size
    ) {
        Resource content = illustrations.requireCurrentTrialContent(id);
        var original = new MediaContent(content, "image/webp", id + ".webp");
        var image = size == null ? original : thumbnails.renderIllustration(id, original, ThumbnailSize.parse(size));
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(image.mimeType()))
            .cacheControl(CacheControl.noStore())
            .body(image.resource());
    }
}
