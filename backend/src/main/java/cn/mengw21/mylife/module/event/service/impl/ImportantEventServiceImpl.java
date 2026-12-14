package cn.mengw21.mylife.module.event.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.util.RecordVersions;
import cn.mengw21.mylife.module.record.creation.RecordCreationService;
import cn.mengw21.mylife.module.record.creation.RecordCreationService.RecordType;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.trash.model.DeletedRecordType;
import cn.mengw21.mylife.module.trash.service.DeletedRecordService;
import cn.mengw21.mylife.module.diary.entity.Diary;
import cn.mengw21.mylife.module.diary.mapper.DiaryMapper;
import cn.mengw21.mylife.module.event.dto.ImportantEventSaveRequest;
import cn.mengw21.mylife.module.event.entity.EventMediaLink;
import cn.mengw21.mylife.module.event.entity.ImportantEvent;
import cn.mengw21.mylife.module.event.mapper.EventMediaLinkMapper;
import cn.mengw21.mylife.module.event.mapper.ImportantEventMapper;
import cn.mengw21.mylife.module.event.service.ImportantEventService;
import cn.mengw21.mylife.module.event.vo.ImportantEventVO;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.stage.service.LifeStageOwnershipGuard;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.service.TimelineDailySummaryService;
import cn.mengw21.mylife.module.trial.service.record.TrialRecordFilter;
import cn.mengw21.mylife.module.trial.service.record.TrialRecordReference;
import cn.mengw21.mylife.module.trial.service.record.TrialRecordService;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ImportantEventServiceImpl implements ImportantEventService {

    private final ImportantEventMapper eventMapper;
    private final EventMediaLinkMapper eventMediaLinkMapper;
    private final DiaryMapper diaryMapper;
    private final LifeStageOwnershipGuard lifeStageOwnershipGuard;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final TimelineDailySummaryService timelineSummaries;
    private final RecordCreationService creationService;
    private final DeletedRecordService deletedRecords;
    private final AccountWriteLock accountWriteLock;
    private final TrialRecordService trialRecords;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ImportantEventVO> page(
        long pageNo,
        long pageSize,
        LocalDate from,
        LocalDate to,
        Long stageId
    ) {
        RecordDates.validateRange(from, to);
        Long userId = CurrentUser.requireUserId();

        Long templateUserId = CurrentUser.getTrialTemplateUserId();
        if (templateUserId != null) {
            return pageTrialEvents(userId, templateUserId, pageNo, pageSize, new TrialRecordFilter(
                from, to, stageId, null, null
            ));
        }

        var query = Wrappers.<ImportantEvent>lambdaQuery().eq(ImportantEvent::getUserId, userId);
        if (from != null) {
            query.ge(ImportantEvent::getEventDate, from);
        }
        if (to != null) {
            query.le(ImportantEvent::getEventDate, to);
        }
        if (stageId != null) {
            query.eq(ImportantEvent::getStageId, stageId);
        }
        // 日期相同的事件按 ID 倒序排列，分页时仍有确定顺序。
        query.orderByDesc(ImportantEvent::getEventDate)
            .orderByDesc(ImportantEvent::getId);

        IPage<ImportantEvent> result = eventMapper.selectPage(new Page<>(pageNo, pageSize), query);
        Map<Long, List<Long>> mediaIdsByEventId = findMediaIdsByEventId(result.getRecords());
        return PageResponse.of(
            result,
            event -> toEventVO(event.getId(), event, true, event.getDiaryId(),
                mediaIdsByEventId.getOrDefault(event.getId(), List.of()))
        );
    }

    private PageResponse<ImportantEventVO> pageTrialEvents(
        long userId,
        long templateUserId,
        long pageNo,
        long pageSize,
        TrialRecordFilter filter
    ) {
        var page = trialRecords.pageVisibleRecords(EntryType.EVENT, userId, templateUserId, pageNo, pageSize, filter);
        var records = trialRecords.loadPageRecords(page.getRecords(), eventMapper);
        var privateEvents = records.values().stream().filter(event -> event.getUserId() == userId).toList();
        var diaryIds = privateEvents.stream().map(ImportantEvent::getDiaryId).filter(Objects::nonNull).toList();
        var visibleDiaryIds = trialRecords.findVisibleIds(EntryType.DIARY, userId, diaryIds);
        var media = findMediaIdsByEventId(privateEvents);
        return PageResponse.of(page, reference -> {
            var event = records.get(reference.recordId());
            Long diaryId = event.getDiaryId();
            if (reference.isOwnedBy(userId) && diaryId != null) {
                diaryId = visibleDiaryIds.getOrDefault(diaryId, diaryId);
            }
            return toEventVO(reference.visibleId(), event, reference.isOwnedBy(userId), diaryId,
                media.getOrDefault(reference.recordId(), List.of()));
        });
    }

    @Override
    @Transactional(readOnly = true)
    public ImportantEventVO getDetail(Long id) {
        long userId = CurrentUser.requireUserId();
        TrialRecordReference reference = trialRecords.requireRecord(EntryType.EVENT, userId, id, "事件不存在");
        ImportantEvent event = requireOwnedEvent(reference.ownerUserId(), reference.recordId());
        if (!reference.isOwnedBy(userId)) {
            return toEventVO(reference.visibleId(), event, false, null, List.of());
        }
        Long diaryId = event.getDiaryId();
        if (diaryId != null) {
            diaryId = trialRecords.findVisibleIds(EntryType.DIARY, userId, List.of(diaryId))
                .getOrDefault(diaryId, diaryId);
        }
        var media = findMediaIdsByEventId(List.of(event)).getOrDefault(event.getId(), List.of());
        return toEventVO(reference.visibleId(), event, true, diaryId, media);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(ImportantEventSaveRequest request, String requestKey) {
        long userId = accountWriteLock.lockCurrentUser();
        var fields = JsonNodeFactory.instance.arrayNode();
        fields.add(request.title());
        fields.add(request.description());
        fields.add(request.eventDate().toString());
        fields.add(request.stageId());
        fields.add(request.diaryId());
        var photos = fields.addArray();
        if (request.mediaIds() != null) {
            request.mediaIds().stream().distinct().forEach(photos::add);
        }
        return creationService.createOrReplay(userId, RecordType.EVENT, requestKey, fields,
            () -> insertImportantEvent(userId, request));
    }

    private long insertImportantEvent(long userId, ImportantEventSaveRequest request) {
        // 外键只保证关联记录存在，归属校验在账号行锁内进行。
        lifeStageOwnershipGuard.verifyOwnedStageIfPresent(userId, request.stageId());
        Long ownedDiaryId = resolveOwnedDiaryId(userId, request.diaryId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(userId, mediaIds);

        ImportantEvent event = new ImportantEvent();
        event.setUserId(userId);
        applyEventFields(event, request, ownedDiaryId);
        eventMapper.insert(event);

        insertEventMediaLinks(event.getId(), mediaIds);
        timelineSummaries.refreshDate(userId, EntryType.EVENT, event.getEventDate());
        return event.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, ImportantEventSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        TrialRecordReference reference = trialRecords.requireRecord(EntryType.EVENT, userId, id, "事件不存在");
        ImportantEvent event = requireOwnedEvent(reference.ownerUserId(), reference.recordId());
        long nextVersion = RecordVersions.nextVersion(event.getVersion(), request.expectedVersion());
        lifeStageOwnershipGuard.verifyOwnedStageIfPresent(userId, request.stageId());
        Long ownedDiaryId = resolveOwnedDiaryId(userId, request.diaryId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(userId, mediaIds);

        if (!reference.isOwnedBy(userId)) {
            ImportantEvent copy = new ImportantEvent();
            copy.setUserId(userId);
            copy.setVersion(nextVersion);
            applyEventFields(copy, request, ownedDiaryId);
            eventMapper.insert(copy);
            trialRecords.insertPrivateCopy(EntryType.EVENT, userId, reference.visibleId(), copy.getId());
            insertEventMediaLinks(copy.getId(), mediaIds);
            timelineSummaries.refreshDate(userId, EntryType.EVENT, copy.getEventDate());
            return;
        }

        LocalDate previousDate = event.getEventDate();
        applyEventFields(event, request, ownedDiaryId);
        event.setVersion(nextVersion);
        int updated = eventMapper.update(event, Wrappers.<ImportantEvent>lambdaUpdate()
            .eq(ImportantEvent::getId, event.getId())
            .eq(ImportantEvent::getUserId, userId)
            .eq(ImportantEvent::getVersion, request.expectedVersion()));
        if (updated != 1) {
            throw RecordVersions.conflict();
        }
        replaceEventMediaLinks(event.getId(), mediaIds);
        timelineSummaries.refreshAfterDateChange(userId, EntryType.EVENT, previousDate, event.getEventDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long expectedVersion) {
        long userId = accountWriteLock.lockCurrentUser();
        TrialRecordReference reference = trialRecords.requireRecord(EntryType.EVENT, userId, id, "事件不存在");
        ImportantEvent event = requireOwnedEvent(reference.ownerUserId(), reference.recordId());
        if (expectedVersion != null && !expectedVersion.equals(event.getVersion())) {
            throw RecordVersions.conflict();
        }
        trialRecords.hideTemplateRecordIfPresent(EntryType.EVENT, userId, reference);
        if (reference.isOwnedBy(userId)) {
            deletedRecords.archiveBeforeDelete(userId, DeletedRecordType.EVENT, event.getId());
            eventMapper.deleteById(event.getId());
            timelineSummaries.refreshDate(userId, EntryType.EVENT, event.getEventDate());
        }
    }

    private ImportantEvent requireOwnedEvent(long userId, Long eventId) {
        ImportantEvent event = eventMapper.selectOne(
            Wrappers.<ImportantEvent>lambdaQuery()
                .eq(ImportantEvent::getId, eventId)
                .eq(ImportantEvent::getUserId, userId)
        );
        if (event == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "事件不存在");
        }
        return event;
    }

    private Long resolveOwnedDiaryId(long userId, Long diaryId) {
        if (diaryId == null) {
            return null;
        }
        TrialRecordReference reference = trialRecords.requireRecord(EntryType.DIARY, userId, diaryId, "日记不存在");
        Long count = diaryMapper.selectCount(
            Wrappers.<Diary>lambdaQuery()
                .eq(Diary::getId, reference.recordId())
                .eq(Diary::getUserId, userId)
        );
        if (count == 0) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "日记不存在");
        }
        return reference.recordId();
    }

    private void applyEventFields(ImportantEvent event, ImportantEventSaveRequest request, Long ownedDiaryId) {
        event.setTitle(request.title());
        event.setEventDate(request.eventDate());
        event.setDescription(request.description());
        event.setStageId(request.stageId());
        event.setDiaryId(ownedDiaryId);
    }

    private void replaceEventMediaLinks(Long eventId, List<Long> mediaIds) {
        eventMediaLinkMapper.delete(
            Wrappers.<EventMediaLink>lambdaQuery().eq(EventMediaLink::getEventId, eventId)
        );
        insertEventMediaLinks(eventId, mediaIds);
    }

    // 调用方已校验照片 ID 并持有行锁。同一照片在一个事件中只关联一次。
    private void insertEventMediaLinks(Long eventId, List<Long> mediaIds) {
        for (Long mediaId : mediaIds.stream().distinct().toList()) {
            EventMediaLink link = new EventMediaLink();
            link.setEventId(eventId);
            link.setMediaId(mediaId);
            eventMediaLinkMapper.insert(link);
        }
    }

    private Map<Long, List<Long>> findMediaIdsByEventId(List<ImportantEvent> events) {
        if (events.isEmpty()) {
            return Map.of();
        }
        List<Long> eventIds = events.stream()
            .map(ImportantEvent::getId)
            .toList();
        List<EventMediaLink> links = eventMediaLinkMapper.selectList(
            Wrappers.<EventMediaLink>lambdaQuery()
                .in(EventMediaLink::getEventId, eventIds)
                .orderByAsc(EventMediaLink::getId)
        );
        return links.stream()
            .collect(Collectors.groupingBy(
                EventMediaLink::getEventId,
                Collectors.mapping(EventMediaLink::getMediaId, Collectors.toList())
            ));
    }

    private ImportantEventVO toEventVO(
        Long visibleId,
        ImportantEvent event,
        boolean ownRecord,
        Long visibleDiaryId,
        List<Long> mediaIds
    ) {
        return new ImportantEventVO(
            visibleId,
            event.getVersion(),
            event.getTitle(),
            event.getEventDate(),
            event.getDescription(),
            ownRecord ? event.getStageId() : null,
            ownRecord ? visibleDiaryId : null,
            mediaIds,
            event.getCreatedAt(),
            event.getUpdatedAt()
        );
    }
}
