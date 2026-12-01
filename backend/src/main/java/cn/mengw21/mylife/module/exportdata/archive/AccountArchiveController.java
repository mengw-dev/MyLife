package cn.mengw21.mylife.module.exportdata.archive;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.Semaphore;

@RestController
@RequiredArgsConstructor
public class AccountArchiveController {

    private final AccountArchiveService archives;
    private final Semaphore archiveSlot = new Semaphore(1);

    @PostMapping("/api/v1/exports/archive")
    public void exportArchive(HttpServletResponse response) throws IOException {
        if (!archiveSlot.tryAcquire()) {
            throw new BusinessException(ApiResponse.CONFLICT, "正在生成或下载资料，请稍后重试");
        }
        try {
            var file = archives.createAccountArchive();
            try {
                response.setContentType("application/zip");
                response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
                response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                    .filename("mylife-archive-" + LocalDate.now(ZoneOffset.UTC) + ".zip")
                    .build().toString());
                response.setContentLengthLong(Files.size(file));
                Files.copy(file, response.getOutputStream());
            } finally {
                Files.deleteIfExists(file);
            }
        } finally {
            archiveSlot.release();
        }
    }
}
