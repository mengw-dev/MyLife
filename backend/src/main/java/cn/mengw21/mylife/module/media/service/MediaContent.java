package cn.mengw21.mylife.module.media.service;

import org.springframework.core.io.Resource;

/**
 * 照片文件内容（原图或缩略图，鉴权通过后返回）
 *
 * @param resource     文件资源
 * @param mimeType     文件 MIME 类型
 * @param originalName 下载文件名
 */
public record MediaContent(
    Resource resource,
    String mimeType,
    String originalName
) {
}
