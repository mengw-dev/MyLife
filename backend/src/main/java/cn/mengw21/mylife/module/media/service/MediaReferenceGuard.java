package cn.mengw21.mylife.module.media.service;

/** 删除照片前检查跨业务关联。调用者已锁定当前账号和该账号的照片。 */
public interface MediaReferenceGuard {
    void requireMediaUnreferenced(Long mediaId);

    /** 年度精选跟随源照片删除，封面、正文关联和草稿仍须提前校验。 */
    void removeAnnualHighlights(long userId, long mediaId);
}
