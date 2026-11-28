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
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.Semaphore;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/exports")
public class TextExportController {
    private final TextExportService service;
    private final Semaphore exportSlot = new Semaphore(1);

    @PostMapping
    public ResponseEntity<byte[]> export(@RequestBody JsonNode request) throws IOException {
        var include = readIncludedSections(request);
        if (!exportSlot.tryAcquire()) {
            throw new BusinessException(ApiResponse.CONFLICT, "正在生成其他导出文件，请稍后重试");
        }
        try {
            byte[] file = service.exportJson(include);
            String filename = "mylife-" + LocalDate.now(ZoneOffset.UTC) + ".json";
            return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .headers(headers -> headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build()))
                .body(file);
        } finally {
            exportSlot.release();
        }
    }

    private static List<String> readIncludedSections(JsonNode request) {
        var sections = request.path("include");
        if (!request.isObject() || request.size() != 2 || !"json".equals(request.path("format").asText())
            || !sections.isArray() || sections.isEmpty() || sections.size() > TextExportService.SUPPORTED_SECTIONS.size()) {
            throw invalidExportRequest();
        }
        var selected = new LinkedHashSet<String>();
        for (JsonNode section : sections) {
            String name = section.asText();
            if (!section.isTextual() || !TextExportService.SUPPORTED_SECTIONS.contains(name) || !selected.add(name)) {
                throw invalidExportRequest();
            }
        }
        return List.copyOf(selected);
    }

    private static BusinessException invalidExportRequest() {
        return new BusinessException(ApiResponse.PARAM_ERROR, "请选择有效的 JSON 导出范围");
    }
}
