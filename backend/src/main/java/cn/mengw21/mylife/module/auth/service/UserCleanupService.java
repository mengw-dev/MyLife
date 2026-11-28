package cn.mengw21.mylife.module.auth.service;

/** 按外键依赖顺序清理用户的业务数据。 */
public interface UserCleanupService {

    /**
     * 删除指定用户的全部个人业务数据（含关系表、媒体文件物理文件）
     *
     * @param userId 用户 ID
     */
    void deleteUserOwnedData(Long userId);
}
