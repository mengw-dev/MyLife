package cn.mengw21.mylife.module.timeline.vo.day;

import cn.mengw21.mylife.module.timeline.vo.shared.TimelinePaginationVO;
public record TimelineDayPaginationVO(
    TimelinePaginationVO diary,
    TimelinePaginationVO study,
    TimelinePaginationVO event
) {
}
