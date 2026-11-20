package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.aliyun.oss.OSS;
import com.hotel.system.config.OssConfig;
import com.hotel.system.service.FileStorageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@ConditionalOnProperty(name = "file.storage.type", havingValue = "oss")
public class OssFileStorageServiceImpl implements FileStorageService {

    @Autowired
    private OSS ossClient;

    @Autowired
    private OssConfig ossConfig;

    @Override
    public String upload(MultipartFile file, String module) {
        String originName = file.getOriginalFilename();
        String suffix = extractSuffix(originName);
        String objectKey = buildObjectKey(module, suffix);

        try (InputStream is = file.getInputStream()) {
            ossClient.putObject(ossConfig.getBucketName(), objectKey, is);
        } catch (IOException e) {
            throw new BusinessException("文件上传失败: " + e.getMessage());
        }

        return getAccessUrl(objectKey);
    }

    @Override
    public List<String> uploadBatch(List<MultipartFile> files, String module) {
        if (files == null || files.isEmpty()) {
            throw new BusinessException("上传文件列表不能为空");
        }
        if (files.size() > 5) {
            throw new BusinessException("单次最多上传5个文件");
        }

        List<String> urls = new ArrayList<>();
        for (MultipartFile file : files) {
            urls.add(upload(file, module));
        }
        return urls;
    }

    @Override
    public void delete(String fileUrl) {
        String objectKey = parseObjectKey(fileUrl);
        if (objectKey == null || objectKey.isEmpty()) {
            throw new BusinessException("无法解析文件路径");
        }
        ossClient.deleteObject(ossConfig.getBucketName(), objectKey);
    }

    @Override
    public String getAccessUrl(String objectKey) {
        return ossConfig.getAccessUrlPrefix() + "/" + objectKey;
    }

    private String buildObjectKey(String module, String suffix) {
        String dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String uuid = UUID.randomUUID().toString().replace("-", "");
        return ossConfig.getBasePath() + module + "/" + dateStr + "/" + uuid + suffix;
    }

    private String extractSuffix(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf("."));
    }

    private String parseObjectKey(String fileUrl) {
        if (fileUrl == null || fileUrl.isEmpty()) {
            return null;
        }
        // https://bucket.endpoint/hotel/avatar/20260508/xxx.jpg → hotel/avatar/20260508/xxx.jpg
        String ossHost = ossConfig.getEndpoint();
        String bucket = ossConfig.getBucketName();
        String prefix = "https://" + bucket + "." + ossHost + "/";

        if (fileUrl.startsWith(prefix)) {
            return fileUrl.substring(prefix.length());
        }

        String cdnHost = ossConfig.getCdnDomain();
        if (cdnHost != null && !cdnHost.isEmpty()) {
            String cdnPrefix = "https://" + cdnHost + "/";
            if (fileUrl.startsWith(cdnPrefix)) {
                return fileUrl.substring(cdnPrefix.length());
            }
        }

        // fallback: 判断是否以 https:// 开头，取第一个 / 之后的内容
        if (fileUrl.contains("://")) {
            int idx = fileUrl.indexOf("/", fileUrl.indexOf("://") + 3);
            if (idx > 0) {
                return fileUrl.substring(idx + 1);
            }
        }
        return null;
    }
}
