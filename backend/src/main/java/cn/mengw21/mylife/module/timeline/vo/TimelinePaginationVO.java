package cn.mengw21.mylife.module.timeline.vo;

public record TimelinePaginationVO(
    long page,
    int pageSize,
    long total,
    long pages
) {
}
