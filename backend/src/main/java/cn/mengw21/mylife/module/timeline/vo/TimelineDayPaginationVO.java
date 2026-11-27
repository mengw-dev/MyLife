package cn.mengw21.mylife.module.timeline.vo;

public record TimelineDayPaginationVO(
    TimelinePaginationVO diary,
    TimelinePaginationVO study,
    TimelinePaginationVO event
) {
}
