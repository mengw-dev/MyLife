package cn.mengw21.mylife.module.exportdata.archive.jobs;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.storage.PrivateObjectStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/exports/archive/jobs")
@ConditionalOnProperty(name = "mylife.cluster.enabled", havingValue = "true")
public class AccountArchiveJobController {

    private final AccountArchiveJobs jobs;
    private final PrivateObjectStorage storage;

    @GetMapping("/latest")
    public ApiResponse<AccountArchiveJobs.JobStatus> latest() {
        return ApiResponse.success(jobs.latest());
    }

    @PostMapping
    public ApiResponse<AccountArchiveJobs.JobStatus> enqueue() {
        return ApiResponse.success(jobs.enqueue());
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> download(@PathVariable String id) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType("application/zip"))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=mylife-archive.zip")
            .body(storage.open(jobs.requireDownloadKey(id)));
    }
}
