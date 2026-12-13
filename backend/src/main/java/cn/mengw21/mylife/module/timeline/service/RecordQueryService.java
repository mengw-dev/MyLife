package cn.mengw21.mylife.module.timeline.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.mapper.TimelineReadMapper;
import cn.mengw21.mylife.module.timeline.vo.TimelineLibraryItemVO;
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
    private final TimelineReadMapper mapper;

    public PageResponse<TimelineLibraryItemVO> listLibraryRecords(
        String types,
        String q,
        int page,
        int size
    ) {
        var codes = EntryType.parse(types).stream().map(EntryType::getCode).collect(Collectors.toSet());
        return queryRecordPage(codes, q, null, null, null, page, size);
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
        return new PageResponse<>(records, page, size, total, Math.ceilDiv(total, size));
    }
}
