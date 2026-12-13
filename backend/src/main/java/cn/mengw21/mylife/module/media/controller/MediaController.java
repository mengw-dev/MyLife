package cn.mengw21.mylife.module.media.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.module.media.dto.MediaMetadataUpdateRequest;
import cn.mengw21.mylife.module.media.service.MediaContent;
import cn.mengw21.mylife.module.media.service.MediaService;
import cn.mengw21.mylife.module.media.service.thumbnail.ThumbnailSize;
import cn.mengw21.mylife.module.media.vo.MediaVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@Tag(name = "照片", description = "上传 / 列表 / 详情 / 修改资料 / 原图 / 缩略图 / 删除")
@Validated
@RestController
@RequestMapping("/api/v1/media")
@RequiredArgsConstructor
public class MediaController {

    private static final int MAX_PAGE_SIZE = 100;

    private final MediaService mediaService;

    /** 上传照片 */
    @Operation(
        summary = "上传照片",
        description = "multipart/form-data，必填 file，可选 description 和 takenDate；仅支持 JPEG/PNG/WebP/GIF，单张最大 10MB，服务端校验真实文件签名"
    )
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MediaVO> upload(
        @RequestPart("file") MultipartFile file,
        @RequestParam(required = false) String description,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate takenDate
    ) {
        return ApiResponse.success(mediaService.upload(file, description, takenDate));
    }

    /** 照片列表 */
    @Operation(summary = "照片列表", description = "按上传时间倒序分页返回")
    @GetMapping
    public ApiResponse<PageResponse<MediaVO>> page(
        @Parameter(description = "页码（从 1 开始）") @RequestParam(defaultValue = "1") @Min(1) long page,
        @Parameter(description = "每页条数（1-100）")
        @RequestParam(defaultValue = "20")
        @Min(1)
        @Max(MAX_PAGE_SIZE)
        long pageSize,
        @Parameter(description = "按文件名或描述关键词过滤") @RequestParam(required = false) @Size(max = 100) String q,
        @Parameter(description = "仅列出本人上传的照片，不包含体验模板插图")
        @RequestParam(defaultValue = "false") boolean ownedOnly
    ) {
        return ApiResponse.success(mediaService.page(page, pageSize, q, ownedOnly));
    }

    /** 照片详情 */
    @Operation(summary = "照片详情")
    @GetMapping("/{id}")
    public ApiResponse<MediaVO> detail(@PathVariable Long id) {
        return ApiResponse.success(mediaService.getDetail(id));
    }

    @Operation(summary = "更新照片资料", description = "模板照片的修改只对本次体验生效")
    @PutMapping("/{id}")
    public ApiResponse<MediaVO> updateMetadata(
        @PathVariable Long id,
        @Valid @RequestBody MediaMetadataUpdateRequest request
    ) {
        return ApiResponse.success(mediaService.updateMetadata(id, request));
    }

    /** 获取照片原图（登录 + 归属校验） */
    @Operation(summary = "获取照片原图", description = "鉴权后流式返回图片二进制，私人照片不允许公开静态访问")
    @GetMapping("/{id}/content")
    public ResponseEntity<Resource> content(@PathVariable Long id) {
        return photoResponse(mediaService.getContent(id));
    }

    @Operation(summary = "获取照片缩略图", description = "鉴权后返回小尺寸图片，size 为 small 或 medium")
    @GetMapping("/{id}/thumbnail")
    public ResponseEntity<Resource> thumbnail(
        @PathVariable Long id,
        @RequestParam(defaultValue = "small") String size
    ) {
        return photoResponse(mediaService.getThumbnail(id, ThumbnailSize.parse(size)));
    }

    private ResponseEntity<Resource> photoResponse(MediaContent content) {
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(content.mimeType()))
            .cacheControl(CacheControl.noStore())
            .headers(headers -> headers.setContentDisposition(ContentDisposition.inline()
                .filename(content.originalName(), StandardCharsets.UTF_8).build()))
            .body(content.resource());
    }

    /** 删除照片 */
    @Operation(summary = "删除照片", description = "体验模板照片仅对本次相册隐藏，自己上传的照片仍受引用保护")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        mediaService.delete(id);
        return ApiResponse.success("照片已删除", null);
    }
}
