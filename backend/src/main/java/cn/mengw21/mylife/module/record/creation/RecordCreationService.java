package cn.mengw21.mylife.module.record.creation;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import com.fasterxml.jackson.databind.node.ArrayNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.LongSupplier;

@Service
@RequiredArgsConstructor
public class RecordCreationService {

    public enum RecordType { STUDY, EVENT }

    private final RecordCreationReceiptMapper receipts;

    /** 调用方在同一事务内持有账号写锁，回执随业务写入一起提交。 */
    public long createOrReplay(
        long userId,
        RecordType type,
        String key,
        ArrayNode fields,
        LongSupplier create
    ) {
        if (key == null) {
            return create.getAsLong();
        }
        String hash = hashFields(fields);
        RecordCreationReceipt receipt = receipts.findReceipt(userId, type.name(), key);
        if (receipt != null) {
            if (!receipt.requestHash().equals(hash)) {
                throw new BusinessException(ApiResponse.RECORD_CREATION_CONFLICT, "该创建标识已用于其他内容");
            }
            if (receipt.recordId() == null) {
                throw new BusinessException(ApiResponse.RECORD_CREATION_CONFLICT, "本次创建的记录已删除");
            }
            return receipt.recordId();
        }
        long id = create.getAsLong();
        receipts.insertReceipt(userId, type.name(), key, hash,
            type == RecordType.STUDY ? id : null, type == RecordType.EVENT ? id : null);
        return id;
    }

    private String hashFields(ArrayNode fields) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(fields.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("无法计算创建请求摘要", e);
        }
    }
}
