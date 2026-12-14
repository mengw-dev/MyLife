package cn.mengw21.mylife.module.trash.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.tasks.ScheduledJobLock;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.service.TimelineDailySummaryService;
import cn.mengw21.mylife.module.trash.mapper.DeletedRecordMapper;
import cn.mengw21.mylife.module.trash.model.DeletedRecordReference;
import cn.mengw21.mylife.module.trash.model.DeletedRecordType;
import cn.mengw21.mylife.module.trash.vo.DeletedRecordVO;
import cn.mengw21.mylife.module.trash.vo.RestoreResultVO;
import cn.mengw21.mylife.module.yearprofile.highlight.YearHighlights;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeletedRecordService {

    private final DeletedRecordMapper mapper;
    private final AccountWriteLock accountWriteLock;
    private final MediaOwnershipGuard mediaOwnership;
    private final TimelineDailySummaryService timeline;
    private final YearHighlights highlights;
    private final ScheduledJobLock jobLock;

    /** 业务删除已取得账号锁。在外键解除关联之前，保存记录和当时仍指向它的引用。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void archiveBeforeDelete(long userId, DeletedRecordType type, long recordId) {
        if (CurrentUser.getTrialTemplateUserId() != null) {
            if (type == DeletedRecordType.DIARY || type == DeletedRecordType.EVENT) {
                highlights.removePermanently(userId, EntryType.valueOf(type.name()).getCode(), recordId);
            }
            return;
        }
        if (mapper.archiveRecord(userId, type, recordId) != 1) {
            throw unavailable();
        }
        long id = mapper.findArchivedId(userId, type, recordId);
        setYearbookArchive(userId, type, recordId, id);
        if (type.getMediaTable() != null) {
            mapper.archiveMediaLinks(id, type, recordId);
        }
        switch (type) {
            case DIARY -> mapper.archiveDiaryReferences(userId, id, recordId);
            case NOTE -> mapper.archiveNoteReferences(userId, id, recordId);
            case STUDY, EVENT -> mapper.captureDeletedParent(userId, id);
        }
    }

    public PageResponse<DeletedRecordVO> page(int page, int pageSize) {
        return PageResponse.of(mapper.pageRecords(new Page<>(page, pageSize), CurrentUser.requireUserId()));
    }

    @Transactional
    public RestoreResultVO restore(long id) {
        long userId = accountWriteLock.lockCurrentUser();
        DeletedRecordReference record = lockAvailableRecord(userId, id);
        DeletedRecordType type = record.recordType();
        long recordId = record.recordId();
        RestoreResultVO result = mapper.findRestoreChanges(userId, id);
        if (type == DeletedRecordType.NOTE) {
            mapper.ensureRecoveryCategory(userId, id);
        }
        if (mapper.restoreRecord(userId, type, id) != 1) {
            throw unavailable();
        }
        if (type.getMediaTable() != null) {
            mediaOwnership.lockOwnedMediaFiles(userId, mapper.findRemainingMediaIds(userId, id));
            mapper.restoreMediaLinks(userId, id, type, recordId);
        }
        if (type == DeletedRecordType.DIARY) {
            mapper.restoreDiaryReferences(userId, id, recordId);
        }
        if (type == DeletedRecordType.NOTE) {
            mapper.restoreNoteReferences(userId, id, recordId);
        } else {
            if (type == DeletedRecordType.STUDY || type == DeletedRecordType.EVENT) {
                mapper.rememberRestoredChild(userId, id);
            }
            mapper.restoreCreationReceipt(userId, type, id);
            timeline.refreshDate(userId, EntryType.valueOf(type.name()), record.recordDate());
        }
        setYearbookArchive(userId, type, recordId, null);
        mapper.deleteArchive(userId, id);
        return result;
    }

    // 回收站到期或彻底删除时随档案级联清理，恢复时先解除绑定。
    private void setYearbookArchive(long userId, DeletedRecordType type, long recordId, Long archiveId) {
        if (type == DeletedRecordType.NOTE) {
            return;
        }
        String code = EntryType.valueOf(type.name()).getCode();
        mapper.setBookmarkArchive(userId, code, recordId, archiveId);
        if (type == DeletedRecordType.DIARY || type == DeletedRecordType.EVENT) {
            highlights.setRecordArchive(userId, code, recordId, archiveId);
        }
        if (type == DeletedRecordType.DIARY) {
            mapper.setAfterthoughtArchive(userId, recordId, archiveId);
        }
    }

    @Transactional
    public void deletePermanently(long id) {
        long userId = accountWriteLock.lockCurrentUser();
        lockAvailableRecord(userId, id);
        mapper.deleteArchive(userId, id);
    }

    @Scheduled(cron = "${mylife.trash-cleanup-cron:0 * * * * *}")
    public void purgeExpired() {
        jobLock.runIfAvailable("trash-cleanup", mapper::purgeExpired);
    }

    private DeletedRecordReference lockAvailableRecord(long userId, long id) {
        DeletedRecordReference record = mapper.lockAvailableRecord(userId, id);
        if (record == null) {
            throw unavailable();
        }
        return record;
    }

    private BusinessException unavailable() {
        return new BusinessException(ApiResponse.NOT_FOUND, "已删除记录不存在或已过期");
    }
}
