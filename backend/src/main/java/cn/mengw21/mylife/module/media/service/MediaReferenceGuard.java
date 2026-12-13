package cn.mengw21.mylife.module.media.service;

/** 删除照片前检查跨业务关联。调用者已锁定当前账号和该账号的照片。 */
public interface MediaReferenceGuard {
    void requireMediaUnreferenced(Long mediaId);
}
