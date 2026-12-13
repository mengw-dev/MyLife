package cn.mengw21.mylife.module.trial.service.record;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.entity.BaseEntity;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.trial.mapper.TrialRecordMapper;
import cn.mengw21.mylife.module.trial.mapper.TrialRecordMapper.CopyMapping;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrialRecordService {

    private final TrialRecordMapper mapper;

    public TrialRecordReference requireRecord(
        EntryType type,
        long userId,
        long visibleId,
        String notFoundMessage
    ) {
        Long templateUserId = CurrentUser.getTrialTemplateUserId();
        if (templateUserId == null) {
            return new TrialRecordReference(visibleId, visibleId, userId);
        }
        TrialRecordReference record = mapper.selectVisibleRecord(type.getCode(), userId, templateUserId, visibleId);
        if (record == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, notFoundMessage);
        }
        return record;
    }

    public IPage<TrialRecordReference> pageVisibleRecords(
        EntryType type,
        long userId,
        long templateUserId,
        long page,
        long size,
        TrialRecordFilter filter
    ) {
        return mapper.selectVisiblePage(new Page<>(page, size), type.getCode(), userId, templateUserId, filter);
    }

    public <T extends BaseEntity> Map<Long, T> loadPageRecords(
        List<TrialRecordReference> references,
        BaseMapper<T> recordMapper
    ) {
        if (references.isEmpty()) {
            return Map.of();
        }
        var recordIds = references.stream().map(TrialRecordReference::recordId).toList();
        var ownerIds = references.stream().map(TrialRecordReference::ownerUserId).distinct().toList();
        return recordMapper.selectList(
            Wrappers.<T>query()
                .in("user_id", ownerIds)
                .in("id", recordIds)
        ).stream().collect(Collectors.toMap(BaseEntity::getId, Function.identity()));
    }

    /** 调用方在同一事务内持有体验账号行锁，并已写入副本。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void insertPrivateCopy(EntryType type, long userId, long visibleId, long copiedRecordId) {
        mapper.insertPrivateCopy(userId, type.getCode(), visibleId, copiedRecordId);
    }

    /** 隐藏原始模板记录或其副本，私有新增记录由业务模块按原规则删除。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void hideTemplateRecordIfPresent(EntryType type, long userId, TrialRecordReference record) {
        if (!record.isOwnedBy(userId) || record.visibleId() != record.recordId()) {
            mapper.hideTemplateRecord(userId, type.getCode(), record.visibleId());
        }
    }

    public Map<Long, Long> findVisibleIds(EntryType type, long userId, Collection<Long> physicalIds) {
        if (CurrentUser.getTrialTemplateUserId() == null || physicalIds.isEmpty()) {
            return Map.of();
        }
        return mapper.selectCopyMappings(type.getCode(), userId, physicalIds).stream()
            .collect(Collectors.toMap(CopyMapping::copiedRecordId, CopyMapping::templateRecordId));
    }
}
