package cn.mengw21.mylife.module.trial.controller;

import cn.mengw21.mylife.module.trial.illustration.CollegeLifeIllustrations;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/trial/illustrations")
@RequiredArgsConstructor
public class TrialIllustrationController {

    private final CollegeLifeIllustrations illustrations;

    @GetMapping("/{id}")
    public ResponseEntity<Resource> getContent(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate id) {
        Resource content = illustrations.requireContent(id);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType("image/webp"))
            .cacheControl(CacheControl.noStore())
            .body(content);
    }
}
