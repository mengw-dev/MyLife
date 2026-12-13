package cn.mengw21.mylife.module.importdata.archive;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    private final InspectedArchiveSlot inspected;
    private final Semaphore uploadSlot = new Semaphore(1);

    @PostMapping(path = "/inspect", consumes = "application/zip")
    public ApiResponse<ArchiveImportOverview> inspect(
        HttpServletRequest request,
        @RequestParam(name = "reuse", defaultValue = "false") boolean reuse
    ) throws IOException {
        return ApiResponse.success(withArchive(request, service::inspect, reuse));
    }

    @PostMapping("/apply-inspected")
    public ApiResponse<ArchiveImportOverview> applyInspected(
        @RequestHeader(value = "X-Archive-Confirmation", defaultValue = "") String confirmation
    ) throws IOException {
        requireConfirmation(confirmation);
        acquireSlot();
        try (var file = inspected.take(CurrentUser.requireUserId(), confirmation)) {
            return ApiResponse.success(service.apply(file, confirmation));
        } finally {
            uploadSlot.release();
        }
    }

    @PostMapping(consumes = "application/zip")
    public ApiResponse<ArchiveImportOverview> apply(
        HttpServletRequest request,
        @RequestHeader(value = "X-Archive-Confirmation", defaultValue = "") String confirmation
    ) throws IOException {
        requireConfirmation(confirmation);
        return ApiResponse.success(withArchive(request, zip -> service.apply(zip, confirmation), false));
    }

    private void requireConfirmation(String confirmation) {
        if (!confirmation.matches("[0-9a-f]{64}")) {
            throw ArchivePackageReader.invalid("请检查资料包后再确认导入");
        }
    }

    private void acquireSlot() {
        if (CurrentUser.getTrialTemplateUserId() != null) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "体验账号不能导入个人资料");
        }
        if (!uploadSlot.tryAcquire()) {
            throw new BusinessException(ApiResponse.CONFLICT, "服务器正在处理另一份资料包，请稍后重试");
        }
    }

    private ArchiveImportOverview withArchive(
        HttpServletRequest request,
        ArchiveAction action,
        boolean reuse
    ) throws IOException {
        if (request.getContentLengthLong() > ArchivePackageReader.MAX_ARCHIVE_BYTES) {
            throw sizeLimit();
        }
        acquireSlot();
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
                boolean transferred = false;
                // OPEN_DELETE：系统在打开时取消目录项或标记句柄关闭时删除；不会暴露临时路径。
                ZipFile archive = null;
                try {
                    archive = new ZipFile(temporary.toFile(), ZipFile.OPEN_READ | ZipFile.OPEN_DELETE);
                    var result = action.run(archive);
                    if (reuse && !result.imported()) {
                        inspected.keep(CurrentUser.requireUserId(), result.confirmation(), archive);
                        transferred = true;
                    }
                    return result;
                } catch (ZipException | com.fasterxml.jackson.core.JacksonException e) {
                    throw ArchivePackageReader.invalid("无法读取资料包，请检查文件是否完整及所用版本");
                } finally {
                    if (archive == null) {
                        Files.deleteIfExists(temporary);
                    } else if (!transferred) {
                        archive.close();
                    }
                }
            } catch (IOException | RuntimeException failure) {
                Files.deleteIfExists(temporary);
                throw failure;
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
