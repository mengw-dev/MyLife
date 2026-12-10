package cn.mengw21.mylife.module.trial.service;

import cn.mengw21.mylife.common.tasks.ScheduledJobLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExpiredTrialCleanupJob {

    private static final int BATCH_SIZE = 100;

    private final TrialLifecycleService lifecycle;
    private final ScheduledJobLock jobLock;

    @Scheduled(cron = "${mylife.trial.cleanup-cron:0 * * * * *}")
    public void cleanExpiredTrials() {
        jobLock.runIfAvailable("trial-cleanup", this::deleteExpiredAccounts);
    }

    private void deleteExpiredAccounts() {
        LocalDateTime cutoff = LocalDateTime.now(ZoneOffset.UTC);
        for (long userId : lifecycle.findExpiredTrialUserIds(cutoff, BATCH_SIZE)) {
            try {
                lifecycle.deleteExpiredTrial(userId, cutoff);
            } catch (RuntimeException exception) {
                log.warn("体验账号清理失败，下次重试，userId={}", userId, exception);
            }
        }
    }
}
