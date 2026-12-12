package cn.mengw21.mylife.module.diary.creation;

import cn.mengw21.mylife.module.diary.dto.DiarySaveRequest;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public record DiaryCreationReceipt(
    String requestHash,
    Long diaryId
) {
    /** 固定字段顺序及空附件语义，摘要仅基于首次创建请求，不受后续编辑影响。 */
    public static String hashRequest(DiarySaveRequest request) {
        var fields = JsonNodeFactory.instance.arrayNode();
        fields.add(request.title());
        fields.add(request.content());
        fields.add(request.recordDate().toString());
        fields.add(request.stageId());
        var media = fields.addArray();
        if (request.mediaIds() != null) {
            request.mediaIds().stream().distinct().forEach(media::add);
        }
        // 旧客户端未记录天气时仍可使用原创建回执重试。
        if (request.weatherCode() != null) {
            fields.add(request.weatherCode().name());
        }
        try {
            var sha256 = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha256.digest(fields.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("无法计算日记创建请求摘要", e);
        }
    }
}
