package cn.mengw21.mylife.module.timeline.vo.shared;

public record TimelinePaginationVO(
    long page,
    int pageSize,
    long total,
    long pages
) {
}
