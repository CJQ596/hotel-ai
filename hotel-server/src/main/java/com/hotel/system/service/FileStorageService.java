package com.hotel.system.service;

import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.util.List;

public interface FileStorageService {

    String upload(MultipartFile file, String module);

    List<String> uploadBatch(List<MultipartFile> files, String module);

    void delete(String fileUrl);

    String getAccessUrl(String objectKey);

    /**
     * 尝试把 objectKey 解析成本地文件。
     *
     * <p>本地存储返回实际文件对象；对象存储（OSS）无法提供本地文件，返回 {@code null}，
     * 由调用方改为重定向到 {@link #getAccessUrl(String)}。
     *
     * @return 本地文件，或 null 表示该存储实现不支持直接读取
     */
    default File resolveFile(String objectKey) {
        return null;
    }
}
