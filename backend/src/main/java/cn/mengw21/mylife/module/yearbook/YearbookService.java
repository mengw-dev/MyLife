package cn.mengw21.mylife.module.yearbook;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaService;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.mapper.TimelineReadMapper;
import cn.mengw21.mylife.module.timeline.service.RecordQueryService;
import cn.mengw21.mylife.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class YearbookService {
    private static final List<String> TYPES = Arrays.stream(EntryType.values()).map(EntryType::getCode).toList();

    private final MediaService media;
    private final RecordQueryService recordQueries;
    private final YearbookMapper mapper;
    private final TimelineReadMapper timeline;
    private final AccountWriteLock accountLock;

    public CoverDetailVO getCover() {
        long userId = CurrentUser.requireUserId();
        Integer first = null;
        Integer last = null;
        // 年月回顾能拓展相机范围，但不能替代真实记录改变封面年代。
        for (String type : TYPES) {
            var dates = timeline.selectRecordDateBounds(type, userId, CurrentUser.getTrialTemplateUserId(), null, today());
            if (dates == null || dates.firstDate() == null) {
                continue;
            }
            int from = dates.firstDate().getYear();
            int to = dates.lastDate().getYear();
            first = first == null ? from : Math.min(first, from);
            last = last == null ? to : Math.max(last, to);
        }
        return new CoverDetailVO(readCover(userId), first, last);
    }

    private CoverVO readCover(long userId) {
        CoverVO saved = mapper.selectCover(userId);
        return saved == null ? new CoverVO("岁月有迹", "", "", 0) : saved;
    }

    @Transactional
    public CoverVO saveCover(CoverSaveRequest request) {
        long userId = accountLock.lockCurrentUser();
        CoverVO current = readCover(userId);
        if (current.version() != request.expectedVersion()) {
            throw new BusinessException(ApiResponse.CONFLICT, "封面已在其他页面更新，请重新读取后核对");
        }
        mapper.saveCover(userId, new CoverSaveRequest(
            request.title().strip(),
            request.dedicationTitle() == null ? current.dedicationTitle() : request.dedicationTitle().strip(),
            request.dedication().strip(),
            request.expectedVersion()
        ));
        return readCover(userId);
    }

    public List<LocalDate> memoryDates(boolean random, LocalDate previous) {
        return mapper.selectMemoryDates(
            CurrentUser.requireUserId(), CurrentUser.getTrialTemplateUserId(), TYPES, today(), random, previous
        );
    }

    public List<YearbookEntryVO> photoEntries(long mediaId) {
        if (media.getDetail(mediaId).templatePhoto()) {
            return recordQueries.linkedTemplateDiaries(mediaId).stream()
                .map(row -> new YearbookEntryVO("diary", row.id(), row.date(), row.title()))
                .toList();
        }
        return mapper.selectPhotoEntries(
            CurrentUser.requireUserId(), CurrentUser.getTrialTemplateUserId(), List.of("diary", "event"), mediaId
        );
    }

    public List<YearbookEntryVO> bookmarks() {
        return mapper.selectBookmarks(CurrentUser.requireUserId(), CurrentUser.getTrialTemplateUserId(), TYPES);
    }

    @Transactional
    public void setBookmark(String type, long id, boolean folded) {
        long userId = accountLock.lockCurrentUser();
        requireVisibleDate(userId, type, id);
        if (folded) {
            mapper.insertBookmark(userId, type, id);
        } else {
            mapper.deleteBookmark(userId, type, id);
        }
    }

    public List<AfterthoughtVO> afterthoughts(long diaryId) {
        long userId = CurrentUser.requireUserId();
        requireVisibleDate(userId, "diary", diaryId);
        return mapper.selectAfterthoughts(userId, diaryId);
    }

    @Transactional
    public List<AfterthoughtVO> append(long diaryId, UUID key, String content) {
        long userId = accountLock.lockCurrentUser();
        LocalDate writtenOn = today();
        if (requireVisibleDate(userId, "diary", diaryId).isAfter(writtenOn)) {
            throw new BusinessException("还未到这篇日记的日期");
        }
        String text = content.strip();
        mapper.insertAfterthought(userId, diaryId, key.toString(), writtenOn, text);
        if (!mapper.matchesAfterthought(userId, diaryId, key.toString(), text)) {
            throw new BusinessException(ApiResponse.CONFLICT, "这次提交的内容已变更或已删除，请重新核对");
        }
        return mapper.selectAfterthoughts(userId, diaryId);
    }

    @Transactional
    public void removeAfterthought(long diaryId, long id) {
        long userId = accountLock.lockCurrentUser();
        requireVisibleDate(userId, "diary", diaryId);
        if (mapper.deleteAfterthought(userId, diaryId, id) == 0) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "这段后来不存在");
        }
    }

    private LocalDate requireVisibleDate(long userId, String type, long id) {
        if (!TYPES.contains(type)) {
            throw new BusinessException("无效的记录类型");
        }
        LocalDate date = mapper.selectVisibleDate(userId, CurrentUser.getTrialTemplateUserId(), type, id);
        if (date == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "记录不存在");
        }
        return date;
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Shanghai"));
    }
}
