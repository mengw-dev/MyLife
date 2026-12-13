package cn.mengw21.mylife.module.trash.vo;

/** 恢复后与删除时原始资料的差异。 */
public record RestoreResultVO(
    int missingMediaCount,
    boolean categoryChanged
) {
}
