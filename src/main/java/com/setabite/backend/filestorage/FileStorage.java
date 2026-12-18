package com.setabite.backend.filestorage;

/** Abhi local disk. S3 aane par sirf nayi implementation likhni hai, baaki code nahi badlega. */
public interface FileStorage {
    void save(String key, byte[] data);

    byte[] read(String key);

    void delete(String key);
}