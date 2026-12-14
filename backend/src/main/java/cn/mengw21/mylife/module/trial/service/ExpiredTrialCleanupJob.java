package cn.mengw21.mylife.module.trial.service;

import cn.mengw21.mylife.common.tasks.ScheduledJobLock;
import cn.mengw21.mylife.module.trial.service.TrialLifecycleService.ExpiredTrial;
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

    // 每次只处理一批；同一轮固定截止时间，避免持续新增的过期账号推迟失败项的重试。
    private LocalDateTime sweepCutoff;
    private ExpiredTrial cursor;

    @Scheduled(cron = "${mylife.trial.cleanup-cron:0 * * * * *}")
    public void cleanExpiredTrials() {
        jobLock.runIfAvailable("trial-cleanup", this::deleteExpiredAccounts);
    }

    private void deleteExpiredAccounts() {
        if (cursor == null) {
            sweepCutoff = LocalDateTime.now(ZoneOffset.UTC);
        }
        var batch = lifecycle.findExpiredTrials(sweepCutoff, cursor, BATCH_SIZE);
        for (var trial : batch) {
            try {
                lifecycle.deleteExpiredTrial(trial.userId(), sweepCutoff);
            } catch (RuntimeException exception) {
                log.warn("体验账号清理失败，下一轮重试，userId={}", trial.userId(), exception);
            }
        }
        // 不按已删除的数量翻页。即使整批都失败，下次也继续扫描之后的账号。
        cursor = batch.size() == BATCH_SIZE ? batch.getLast() : null;
    }
}
