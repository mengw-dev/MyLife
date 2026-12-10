package cn.mengw21.mylife.module.importdata.archive;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.Semaphore;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

@RestController
@RequestMapping("/api/v1/imports/archive")
@RequiredArgsConstructor
public class ArchiveImportController {

    private final ArchiveImportService service;
    private final Semaphore uploadSlot = new Semaphore(1);

    @PostMapping(path = "/inspect", consumes = "application/zip")
    public ApiResponse<ArchiveImportOverview> inspect(HttpServletRequest request) throws IOException {
        return ApiResponse.success(withArchive(request, service::inspect));
    }

    @PostMapping(consumes = "application/zip")
    public ApiResponse<ArchiveImportOverview> apply(
        HttpServletRequest request,
        @RequestHeader(value = "X-Archive-Confirmation", defaultValue = "") String confirmation
    ) throws IOException {
        if (!confirmation.matches("[0-9a-f]{64}")) {
            throw ArchivePackageReader.invalid("请检查资料包后再确认导入");
        }
        return ApiResponse.success(withArchive(request, zip -> service.apply(zip, confirmation)));
    }

    private ArchiveImportOverview withArchive(HttpServletRequest request, ArchiveAction action) throws IOException {
        if (CurrentUser.getTrialTemplateUserId() != null) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "体验账号不能导入个人资料");
        }
        if (request.getContentLengthLong() > ArchivePackageReader.MAX_ARCHIVE_BYTES) throw sizeLimit();
        if (!uploadSlot.tryAcquire()) {
            throw new BusinessException(ApiResponse.CONFLICT, "服务器正在处理另一份资料包，请稍后重试");
        }
        try {
            var temporary = Files.createTempFile("mylife-import-", ".zip");
            try {
                try (var input = request.getInputStream(); var out = Files.newOutputStream(temporary)) {
                    byte[] buffer = new byte[64 * 1024];
                    long total = 0;
                    for (int count; (count = input.read(buffer)) != -1;) {
                        total += count;
                        if (total > ArchivePackageReader.MAX_ARCHIVE_BYTES) throw sizeLimit();
                        out.write(buffer, 0, count);
                    }
                }
                try (var archive = new ZipFile(temporary.toFile())) {
                    return action.run(archive);
                } catch (ZipException | com.fasterxml.jackson.core.JacksonException e) {
                    throw ArchivePackageReader.invalid("无法读取资料包，请检查文件是否完整及所用版本");
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } finally {
            uploadSlot.release();
        }
    }

    private BusinessException sizeLimit() {
        return new BusinessException(ApiResponse.PAYLOAD_TOO_LARGE, "资料包最大为 324 MiB");
    }

    @FunctionalInterface
    private interface ArchiveAction {
        ArchiveImportOverview run(ZipFile file) throws IOException;
    }
}
