package cn.mengw21.mylife.module.media.service;

import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.module.media.dto.MediaMetadataUpdateRequest;
import cn.mengw21.mylife.module.media.service.thumbnail.ThumbnailSize;
import cn.mengw21.mylife.module.media.vo.MediaVO;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * 照片服务
 * <p>
 * 业务规则：同一张照片可被多个记录引用；文件只保存一份；
 * 被引用的照片不允许直接删除（409）；私人照片必须鉴权访问（不允许公开静态 URL）。
 */
public interface MediaService {

    /**
     * 上传照片：校验真实文件类型（魔数）与大小，计算 SHA-256，保存到私有目录
     *
     * @param file 上传文件（multipart/form-data 字段 file）
     * @return 照片信息
     */
    MediaVO upload(MultipartFile file, String description, LocalDate takenDate);

    /**
     * 分页读取相册。体验相册先展示访客上传的照片，再展示模板插图。
     */
    default PageResponse<MediaVO> page(long pageNo, long pageSize, String keyword) {
        return page(pageNo, pageSize, keyword, false);
    }

    PageResponse<MediaVO> page(long pageNo, long pageSize, String keyword, boolean ownedOnly);

    /** 预检使用当前可用量；写入方在账号锁内再次校验。 */
    void requireAvailableSpace(long additionalBytes);

    /** 照片详情 */
    MediaVO getDetail(Long id);

    /** 更新照片资料。体验模板照片的修改只对当前体验生效。 */
    MediaVO updateMetadata(Long id, MediaMetadataUpdateRequest request);

    /**
     * 获取照片原图内容（登录 + 归属校验后流式返回）
     *
     * @return 文件资源（含 MIME 类型与原始文件名）
     */
    MediaContent getContent(Long id);

    MediaContent getThumbnail(Long id, ThumbnailSize size);

    /**
     * 删除照片：仍被引用的照片返回 409
     */
    void delete(Long id);
}
