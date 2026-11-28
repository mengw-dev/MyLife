package cn.mengw21.mylife.module.media.service.upload;

/** 已通过上传校验的照片内容和待写入的元数据。 */
public record ValidatedMediaUpload(
    byte[] bytes,
    String originalName,
    String extension,
    String mimeType,
    String description,
    int width,
    int height
) {
}
