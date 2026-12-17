package cn.mengw21.mylife.module.timeline.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.media.mapper.MediaFileMapper;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.mapper.TimelineReadMapper;
import cn.mengw21.mylife.module.timeline.vo.LibraryDayMarkVO;
import cn.mengw21.mylife.module.timeline.vo.LibraryPositionVO;
import cn.mengw21.mylife.module.timeline.vo.PageIndexVO;
import cn.mengw21.mylife.module.timeline.vo.TimelineLibraryItemVO;
import cn.mengw21.mylife.module.timeline.mapper.TimelineReadMapper.IllustratedDiaryLink;
import cn.mengw21.mylife.module.trial.illustration.CollegeLifeIllustrations;
import cn.mengw21.mylife.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 记录库和全局搜索共享可见性与分页，不再依赖年月预览服务。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecordQueryService {
    private static final Set<String> BOOK_TYPES = Set.of("diary", "study", "event");

    private final TimelineReadMapper mapper;
    private final MediaFileMapper media;
    private final CollegeLifeIllustrations illustrations;

    /** 同一只读快照中获取全书与筛选日期。只传业务日期，不为每个命中项单独查询排名。 */
    public PageIndexVO pageIndex(String types, Long stageId) {
        long userId = CurrentUser.requireUserId();
        Long template = CurrentUser.getTrialTemplateUserId();
        var selected = libraryTypes(types);
        var dates = mapper.selectPageDates(BOOK_TYPES, userId, template, null);
        var matching = stageId == null && selected.equals(BOOK_TYPES)
            ? null : mapper.selectPageDates(selected, userId, template, stageId);
        return new PageIndexVO(dates, matching);
    }

    /** 模板照片不是普通上传的附件。使用不可编辑的插图清单日期，不根据拍摄日猜测关联。 */
    public List<IllustratedDiaryLink> linkedTemplateDiaries(long mediaId) {
        long userId = CurrentUser.requireUserId();
        Long template = CurrentUser.getTrialTemplateUserId();
        if (template == null) {
            return List.of();
        }
        var photo = media.selectTrialAlbumMedia(userId, template, mediaId);
        if (photo == null || photo.getTemplateIllustrationDate() == null) {
            return List.of();
        }
        return findIllustratedDiaries(userId, template, null, photo.getTemplateIllustrationDate());
    }

    private List<IllustratedDiaryLink> findIllustratedDiaries(
        long userId, long template, List<Long> visibleIds, LocalDate illustrationDate
    ) {
        var catalog = illustrations.findForCurrentTrial().orElse(null);
        if (catalog == null) {
            return List.of();
        }
        return mapper.selectIllustratedDiaryLinks(userId, template, visibleIds, illustrationDate).stream()
            .filter(row -> row.original()
                ? catalog.idForDiary(row.date(), row.title()) != null
                : catalog.contains(row.illustrationId()))
            .toList();
    }

    private List<TimelineLibraryItemVO> withIllustrations(
        long userId, Long template, List<TimelineLibraryItemVO> records
    ) {
        if (template == null) {
            return records;
        }
        var ids = records.stream().filter(item -> "diary".equals(item.type()))
            .map(item -> Long.valueOf(item.id())).toList();
        if (ids.isEmpty()) {
            return records;
        }
        var byId = findIllustratedDiaries(userId, template, ids, null).stream()
            .collect(Collectors.toMap(IllustratedDiaryLink::id, IllustratedDiaryLink::illustrationId));
        return records.stream().map(item -> "diary".equals(item.type()) && byId.containsKey(item.id())
            ? item.withIllustration(byId.get(item.id())) : item).toList();
    }

    public PageResponse<TimelineLibraryItemVO> listLibraryRecords(
        String types,
        String q,
        int page,
        int size
    ) {
        var codes = libraryTypes(types);
        return queryRecordPage(codes, q, null, null, null, page, size);
    }

    private Set<String> libraryTypes(String types) {
        return EntryType.parse(types).stream().map(EntryType::getCode).collect(Collectors.toSet());
    }

    public List<LibraryDayMarkVO> listLibraryDayMarks(String types, String q, LocalDate date) {
        RecordDates.validateRange(date, date);
        return mapper.selectLibraryDayMarks(
            libraryTypes(types), CurrentUser.requireUserId(), CurrentUser.getTrialTemplateUserId(),
            q, date.withDayOfMonth(1), date.withDayOfMonth(date.lengthOfMonth())
        );
    }

    public LibraryPositionVO getLibraryPosition(String types, String q, LocalDate date) {
        RecordDates.validateRange(date, date);
        return mapper.selectLibraryPosition(
            libraryTypes(types), CurrentUser.requireUserId(), CurrentUser.getTrialTemplateUserId(), q, date
        );
    }

    public PageResponse<TimelineLibraryItemVO> searchRecords(
        String types,
        String q,
        Long stageId,
        LocalDate from,
        LocalDate to,
        int page,
        int size
    ) {
        RecordDates.validateRange(from, to);
        Set<String> supported = Set.of("diary", "note", "study", "event", "media");
        Set<String> selected = types == null ? supported : new HashSet<>(List.of(types.split(",", -1)));
        if (!supported.containsAll(selected)) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请选择有效的内容类型");
        }
        return queryRecordPage(selected, q, stageId, from, to, page, size);
    }

    private PageResponse<TimelineLibraryItemVO> queryRecordPage(
        Set<String> types,
        String keyword,
        Long stageId,
        LocalDate from,
        LocalDate to,
        int page,
        int size
    ) {
        long userId = CurrentUser.requireUserId();
        Long templateUserId = CurrentUser.getTrialTemplateUserId();
        long total = mapper.countRecords(types, userId, templateUserId, stageId, from, to, keyword);
        long offset = ((long) page - 1) * size;
        List<TimelineLibraryItemVO> records = offset < total
            ? mapper.selectRecords(types, userId, templateUserId, stageId, from, to, keyword, offset, size)
            : List.of();
        return new PageResponse<>(withIllustrations(userId, templateUserId, records),
            page, size, total, Math.ceilDiv(total, size));
    }
}
