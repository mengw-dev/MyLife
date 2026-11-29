package cn.mengw21.mylife.module.auth.service.account;

/** 按外键依赖顺序清理用户的业务数据。 */
public interface UserCleanupService {

    /**
     * 删除指定用户的业务数据并安排提交后清理媒体文件。账号由调用方删除。
     *
     * @param userId 用户 ID
     */
    void deleteUserOwnedData(Long userId);
}
