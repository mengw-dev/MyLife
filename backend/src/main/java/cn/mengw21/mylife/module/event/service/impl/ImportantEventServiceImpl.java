package cn.mengw21.mylife.module.event.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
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
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ImportantEventServiceImpl implements ImportantEventService {

    private final ImportantEventMapper eventMapper;
    private final EventMediaLinkMapper eventMediaLinkMapper;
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
        // 日期相同的事件按 ID 倒序排列，分页时仍有确定顺序。
        query.orderByDesc(ImportantEvent::getEventDate)
            .orderByDesc(ImportantEvent::getId);

        IPage<ImportantEvent> result = eventMapper.selectPage(new Page<>(pageNo, pageSize), query);
        Map<Long, List<Long>> mediaIdsByEventId = findMediaIdsByEventId(result.getRecords());
        return PageResponse.of(
            result,
            event -> toEventVO(event, mediaIdsByEventId.getOrDefault(event.getId(), List.of()))
        );
    }

    @Override
    public ImportantEventVO getDetail(Long id) {
        ImportantEvent event = requireOwnedEvent(CurrentUser.requireUserId(), id);
        List<Long> mediaIds = findMediaIdsByEventId(List.of(event)).getOrDefault(id, List.of());
        return toEventVO(event, mediaIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(ImportantEventSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        // 外键只保证关联记录存在，归属校验在账号行锁内进行。
        verifyOwnedStageIfPresent(userId, request.stageId());
        verifyOwnedDiaryIfPresent(userId, request.diaryId());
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
        long userId = accountWriteLock.lockCurrentUser();
        ImportantEvent event = requireOwnedEvent(userId, id);
        LocalDate previousDate = event.getEventDate();

        verifyOwnedStageIfPresent(userId, request.stageId());
        verifyOwnedDiaryIfPresent(userId, request.diaryId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(userId, mediaIds);

        applyEventFields(event, request);
        eventMapper.updateById(event);

        replaceEventMediaLinks(id, mediaIds);
        timelineSummaries.refreshAfterDateChange(userId, EntryType.EVENT, previousDate, event.getEventDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        long userId = accountWriteLock.lockCurrentUser();
        ImportantEvent event = requireOwnedEvent(userId, id);
        // event_media 随外键级联删除，照片文件仍可用于其他记录。
        eventMapper.deleteById(event.getId());
        timelineSummaries.refreshDate(userId, EntryType.EVENT, event.getEventDate());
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

    private void verifyOwnedStageIfPresent(long userId, Long stageId) {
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

    private void verifyOwnedDiaryIfPresent(long userId, Long diaryId) {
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
            Wrappers.<EventMediaLink>lambdaQuery().in(EventMediaLink::getEventId, eventIds)
        );
        return links.stream()
            .collect(Collectors.groupingBy(
                EventMediaLink::getEventId,
                Collectors.mapping(EventMediaLink::getMediaId, Collectors.toList())
            ));
    }

    private ImportantEventVO toEventVO(ImportantEvent event, List<Long> mediaIds) {
        return new ImportantEventVO(
            event.getId(),
            event.getTitle(),
            event.getEventDate(),
            event.getDescription(),
            event.getStageId(),
            event.getDiaryId(),
            mediaIds,
            event.getCreatedAt(),
            event.getUpdatedAt()
        );
    }
}
