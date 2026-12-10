package cn.mengw21.mylife.common.storage;

import org.springframework.core.io.Resource;

import java.io.IOException;

public interface PrivateObjectStorage {
    void store(String key, Resource content, long size) throws IOException;

    Resource open(String key);

    void delete(String key) throws IOException;
}
