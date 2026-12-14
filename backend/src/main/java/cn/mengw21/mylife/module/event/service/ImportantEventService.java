package cn.mengw21.mylife.module.event.service;

import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.module.event.dto.ImportantEventSaveRequest;
import cn.mengw21.mylife.module.event.vo.ImportantEventVO;

import java.time.LocalDate;

/**
 * 重要事件服务
 * <p>
 * 一条事件最多关联一篇日记；删除日记时事件保留。
 */
public interface ImportantEventService {

    /**
     * 事件分页查询
     *
     * @param pageNo   页码
     * @param pageSize 每页条数
     * @param from     事件日期下限，可空
     * @param to       事件日期上限，可空
     * @param stageId  人生阶段筛选，可空
     */
    PageResponse<ImportantEventVO> page(
        long pageNo,
        long pageSize,
        LocalDate from,
        LocalDate to,
        Long stageId
    );

    ImportantEventVO getDetail(Long id);

    /** 创建事件并返回新事件 ID。 */
    Long create(ImportantEventSaveRequest request, String requestKey);

    /** 修改事件（mediaIds 完整替换照片关联） */
    void update(Long id, ImportantEventSaveRequest request);

    void delete(Long id, Long expectedVersion);
}
