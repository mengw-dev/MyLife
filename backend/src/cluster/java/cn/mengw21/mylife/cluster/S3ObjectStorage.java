package cn.mengw21.mylife.cluster;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.storage.PrivateObjectStorage;
import org.springframework.core.io.AbstractResource;
import org.springframework.core.io.Resource;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

record S3ObjectStorage(S3Client client, String bucket) implements PrivateObjectStorage {

    @Override
    public void store(String key, Resource content, long size) throws IOException {
        try {
            client.putObject(request -> request.bucket(bucket).key(key).contentLength(size),
                RequestBody.fromContentProvider(() -> openStream(content), size, "application/octet-stream"));
        } catch (SdkException | UncheckedIOException exception) {
            throw new IOException("无法写入私有对象存储", exception);
        }
    }

    private InputStream openStream(Resource content) {
        try {
            return content.getInputStream();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @Override
    public Resource open(String key) {
        long size;
        try {
            size = client.headObject(request -> request.bucket(bucket).key(key)).contentLength();
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                throw new BusinessException(ApiResponse.NOT_FOUND, "文件不存在");
            }
            throw exception;
        }
        return new AbstractResource() {
            @Override
            public String getDescription() {
                return "private MyLife object";
            }

            @Override
            public long contentLength() {
                return size;
            }

            @Override
            public InputStream getInputStream() {
                return client.getObject(request -> request.bucket(bucket).key(key));
            }
        };
    }

    @Override
    public void delete(String key) throws IOException {
        try {
            client.deleteObject(request -> request.bucket(bucket).key(key));
        } catch (SdkException exception) {
            throw new IOException("无法删除私有对象", exception);
        }
    }
}
