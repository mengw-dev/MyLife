package cn.mengw21.mylife.module.exportdata;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.Semaphore;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/exports")
public class TextExportController {
    private final TextExportService service;
    private final Semaphore exportSlot = new Semaphore(1);

    @PostMapping
    public ResponseEntity<byte[]> export(@RequestBody JsonNode request) throws IOException {
        var scope = TextExportRequest.fromJson(request);
        if (!exportSlot.tryAcquire()) {
            throw new BusinessException(ApiResponse.CONFLICT, "正在生成其他导出文件，请稍后重试");
        }
        try {
            byte[] file = service.exportRecords(scope);
            boolean markdown = scope.format() == TextExportRequest.Format.MARKDOWN;
            String filename = "mylife-" + LocalDate.now(ZoneOffset.UTC) + (markdown ? ".md" : ".json");
            return ResponseEntity.ok()
                .contentType(markdown ? new MediaType("text", "markdown", StandardCharsets.UTF_8) : MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .headers(headers -> headers.setContentDisposition(
                    ContentDisposition.attachment()
                        .filename(filename)
                        .build()
                ))
                .body(file);
        } finally {
            exportSlot.release();
        }
    }
}
