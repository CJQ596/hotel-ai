package com.hotel.system.config;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 阿里云 OSS 配置。
 *
 * <p>仅当 {@code file.storage.type=oss} 时生效；默认走本地存储，此时本配置类不创建任何 Bean，
 * 也不会要求 {@code aliyun.oss.*} 配置项存在。
 */
@Configuration
@ConditionalOnProperty(name = "file.storage.type", havingValue = "oss")
public class OssConfig {

    @Value("${aliyun.oss.endpoint}")
    private String endpoint;

    @Value("${aliyun.oss.access-key-id}")
    private String accessKeyId;

    @Value("${aliyun.oss.access-key-secret}")
    private String accessKeySecret;

    @Value("${aliyun.oss.bucket-name}")
    private String bucketName;

    @Value("${aliyun.oss.base-path:hotel/}")
    private String basePath;

    @Value("${aliyun.oss.cdn-domain:}")
    private String cdnDomain;

    @Bean(destroyMethod = "shutdown")
    public OSS ossClient() {
        return new OSSClientBuilder().build(endpoint, accessKeyId, accessKeySecret);
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getBucketName() {
        return bucketName;
    }

    public String getBasePath() {
        return basePath;
    }

    public String getCdnDomain() {
        return cdnDomain;
    }

    public String getOssPublicUrl() {
        return "https://" + bucketName + "." + endpoint;
    }

    public String getAccessUrlPrefix() {
        if (cdnDomain != null && !cdnDomain.isEmpty()) {
            return "https://" + cdnDomain;
        }
        return "https://" + bucketName + "." + endpoint;
    }
}
