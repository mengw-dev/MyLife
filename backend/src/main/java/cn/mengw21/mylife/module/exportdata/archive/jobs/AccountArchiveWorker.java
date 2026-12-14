package cn.mengw21.mylife.module.exportdata.archive.jobs;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.storage.PrivateObjectStorage;
import cn.mengw21.mylife.common.tasks.ScheduledJobLock;
import cn.mengw21.mylife.module.exportdata.archive.AccountArchiveService;
import cn.mengw21.mylife.security.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "mylife.cluster.enabled", havingValue = "true")
class AccountArchiveWorker {

    private final ScheduledJobLock lock;
    private final AccountArchiveJobs jobs;
    private final AccountArchiveService archives;
    private final PrivateObjectStorage storage;

    @Scheduled(fixedDelayString = "${mylife.archive-worker-delay-ms:3000}")
    void generateArchive() {
        lock.runIfAvailable("archive-generation", this::runOne);
    }

    @Scheduled(cron = "${mylife.archive-cleanup-cron:0 */10 * * * *}")
    void cleanup() {
        lock.runIfAvailable("archive-cleanup", jobs::reapExpired);
    }

    private void runOne() {
        var run = jobs.claim();
        if (run == null) return;
        var identity = new LoginUser(run.owner(), "", null, null);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(identity, null, identity.getAuthorities()));
        Path file = null;
        try {
            SecurityContextHolder.setContext(context);
            file = archives.createAccountArchive();
            storage.store(run.key(), new FileSystemResource(file), Files.size(file));
            jobs.finish(run, null);
        } catch (Exception exception) {
            log.warn("生成个人资料包失败，jobId={}", run.id(), exception);
            String message = "生成失败，请重试";
            if (exception instanceof BusinessException failure) {
                message = switch (failure.getCode()) {
                    case ApiResponse.PAYLOAD_TOO_LARGE -> "资料超过导出上限";
                    case ApiResponse.CONFLICT -> "照片校验未通过，请核对原图后重试";
                    case ApiResponse.NOT_FOUND -> "无法找到资料包中的原图，请核对后重试";
                    default -> message;
                };
            }
            jobs.finish(run, message);
        } finally {
            SecurityContextHolder.clearContext();
            if (file != null) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException exception) {
                    log.warn("无法清理导出临时文件，jobId={}", run.id(), exception);
                }
            }
        }
    }
}
