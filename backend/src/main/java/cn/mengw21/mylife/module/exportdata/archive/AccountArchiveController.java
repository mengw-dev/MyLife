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
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.Semaphore;

@RestController
@RequiredArgsConstructor
public class AccountArchiveController {

    private final AccountArchiveService archives;
    private final Semaphore archiveSlot = new Semaphore(1);
    // 生成仍然串行，传输期间最多保留两份临时文件，避免慢下载长期占住生成许可。
    private final Semaphore temporaryFiles = new Semaphore(2);

    @PostMapping("/api/v1/exports/archive")
    public void exportArchive(HttpServletResponse response) throws IOException {
        if (!temporaryFiles.tryAcquire()) {
            throw new BusinessException(ApiResponse.CONFLICT, "正在下载其他资料，请稍后重试");
        }
        try {
            Path file = generateArchive();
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
            temporaryFiles.release();
        }
    }

    private Path generateArchive() throws IOException {
        if (!archiveSlot.tryAcquire()) {
            throw new BusinessException(ApiResponse.CONFLICT, "正在生成其他资料，请稍后重试");
        }
        try {
            return archives.createAccountArchive();
        } finally {
            archiveSlot.release();
        }
    }
}
