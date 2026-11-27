package cn.mengw21.mylife.module.event.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.diary.entity.Diary;
import cn.mengw21.mylife.module.diary.mapper.DiaryMapper;
import cn.mengw21.mylife.module.event.dto.ImportantEventSaveRequest;
import cn.mengw21.mylife.module.event.entity.EventMedia;
import cn.mengw21.mylife.module.event.entity.ImportantEvent;
import cn.mengw21.mylife.module.event.mapper.EventMediaMapper;
import cn.mengw21.mylife.module.event.mapper.ImportantEventMapper;
import cn.mengw21.mylife.module.event.service.ImportantEventService;
import cn.mengw21.mylife.module.event.vo.ImportantEventVO;
import cn.mengw21.mylife.module.stage.entity.LifeStage;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMapper;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.service.TimelineDailySummaryService;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 重要事件服务实现
 */
@Service
@RequiredArgsConstructor
public class ImportantEventServiceImpl implements ImportantEventService {

    private final ImportantEventMapper eventMapper;
    private final EventMediaMapper eventMediaMapper;
    private final DiaryMapper diaryMapper;
    private final LifeStageMapper stageMapper;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final TimelineDailySummaryService timelineSummaries;
    private final AccountWriteLock accountWriteLock;

    @Override
    public PageResponse<ImportantEventVO> page(long pageNo, long pageSize, LocalDate from, LocalDate to,
                                               Long stageId) {
        RecordDates.validateRange(from, to);
        Long userId = CurrentUser.requireUserId();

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
        query.orderByDesc(ImportantEvent::getEventDate).orderByDesc(ImportantEvent::getId);

        IPage<ImportantEvent> result = eventMapper.selectPage(new Page<>(pageNo, pageSize), query);
        Map<Long, List<Long>> mediaMap = findMediaIdsByEventId(result.getRecords());
        return PageResponse.of(result, event -> toVO(event, mediaMap));
    }

    @Override
    public ImportantEventVO getDetail(Long id) {
        ImportantEvent event = requireOwnedEvent(id);
        return toVO(event, findMediaIdsByEventId(List.of(event)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(ImportantEventSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        // 关联归属校验：阶段 / 日记（外键只保证 ID 存在）
        requireOwnedStage(userId, request.stageId());
        requireOwnedDiary(userId, request.diaryId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(userId, mediaIds);

        ImportantEvent event = new ImportantEvent();
        event.setUserId(userId);
        applyEventFields(event, request);
        eventMapper.insert(event);

        insertEventMediaLinks(event.getId(), mediaIds);
        timelineSummaries.refreshDate(userId, EntryType.EVENT, event.getEventDate());
        return event.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, ImportantEventSaveRequest request) {
        accountWriteLock.lockCurrentUser();
        ImportantEvent event = requireOwnedEvent(id);
        LocalDate previousDate = event.getEventDate();
        requireOwnedStage(event.getUserId(), request.stageId());
        requireOwnedDiary(event.getUserId(), request.diaryId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(event.getUserId(), mediaIds);

        applyEventFields(event, request);
        eventMapper.updateById(event);

        eventMediaMapper.delete(Wrappers.<EventMedia>lambdaQuery().eq(EventMedia::getEventId, id));
        insertEventMediaLinks(id, mediaIds);
        timelineSummaries.refreshAfterDateChange(event.getUserId(), EntryType.EVENT, previousDate, event.getEventDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        accountWriteLock.lockCurrentUser();
        ImportantEvent event = requireOwnedEvent(id);
        // 关联表随外键级联删除
        eventMapper.deleteById(event.getId());
        timelineSummaries.refreshDate(event.getUserId(), EntryType.EVENT, event.getEventDate());
    }

    /**
     * 校验事件存在且属于当前用户（跨用户 → 404）
     */
    private ImportantEvent requireOwnedEvent(Long id) {
        Long userId = CurrentUser.requireUserId();
        ImportantEvent event = eventMapper.selectOne(
            Wrappers.<ImportantEvent>lambdaQuery()
                .eq(ImportantEvent::getId, id)
                .eq(ImportantEvent::getUserId, userId)
        );
        if (event == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "事件不存在");
        }
        return event;
    }

    private void requireOwnedStage(Long userId, Long stageId) {
        if (stageId == null) {
            return;
        }
        Long count = stageMapper.selectCount(
            Wrappers.<LifeStage>lambdaQuery()
                .eq(LifeStage::getId, stageId)
                .eq(LifeStage::getUserId, userId)
        );
        if (count == 0) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "阶段不存在");
        }
    }

    private void requireOwnedDiary(Long userId, Long diaryId) {
        if (diaryId == null) {
            return;
        }
        Long count = diaryMapper.selectCount(
            Wrappers.<Diary>lambdaQuery()
                .eq(Diary::getId, diaryId)
                .eq(Diary::getUserId, userId)
        );
        if (count == 0) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "日记不存在");
        }
    }

    private void applyEventFields(ImportantEvent event, ImportantEventSaveRequest request) {
        event.setTitle(request.title());
        event.setEventDate(request.eventDate());
        event.setDescription(request.description());
        event.setStageId(request.stageId());
        event.setDiaryId(request.diaryId());
    }

    private void insertEventMediaLinks(Long eventId, List<Long> mediaIds) {
        mediaIds.stream().filter(id -> id != null).distinct().forEach(mediaId -> {
            EventMedia link = new EventMedia();
            link.setEventId(eventId);
            link.setMediaId(mediaId);
            eventMediaMapper.insert(link);
        });
    }

    private Map<Long, List<Long>> findMediaIdsByEventId(List<ImportantEvent> events) {
        List<Long> eventIds = events.stream().map(ImportantEvent::getId).toList();
        if (eventIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return eventMediaMapper.selectList(
                Wrappers.<EventMedia>lambdaQuery().in(EventMedia::getEventId, eventIds))
            .stream()
            .collect(Collectors.groupingBy(
                EventMedia::getEventId,
                Collectors.mapping(EventMedia::getMediaId, Collectors.toList())
            ));
    }

    private ImportantEventVO toVO(ImportantEvent event, Map<Long, List<Long>> mediaMap) {
        return new ImportantEventVO(
            event.getId(),
            event.getTitle(),
            event.getEventDate(),
            event.getDescription(),
            event.getStageId(),
            event.getDiaryId(),
            mediaMap.getOrDefault(event.getId(), List.of()),
            event.getCreatedAt(),
            event.getUpdatedAt()
        );
    }
}
