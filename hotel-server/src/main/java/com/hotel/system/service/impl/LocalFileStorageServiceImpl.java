package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.hotel.system.service.FileStorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 本地文件存储实现（默认）。
 *
 * <p>{@code file.storage.type} 未配置或为 {@code local} 时生效，文件写入
 * {@code file.storage.local-path}（默认 ./uploads），通过 {@code /api/file/download/**} 读取。
 */
@Service
@ConditionalOnProperty(name = "file.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalFileStorageServiceImpl implements FileStorageService {

    @Value("${file.storage.local-path:./uploads}")
    private String localPath;

    @Override
    public String upload(MultipartFile file, String module) {
        String originName = file.getOriginalFilename();
        String suffix = extractSuffix(originName);
        String dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String uuid = UUID.randomUUID().toString().replace("-", "");
        String relativePath = module + "/" + dateStr + "/" + uuid + suffix;

        Path targetPath = safeResolve(relativePath);
        try {
            Files.createDirectories(targetPath.getParent());
            Files.copy(file.getInputStream(), targetPath);
        } catch (IOException e) {
            throw new BusinessException("本地文件写入失败: " + e.getMessage());
        }

        return getAccessUrl(relativePath);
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
        String relativePath = parseRelativePath(fileUrl);
        if (relativePath == null) {
            throw new BusinessException("无法解析文件路径");
        }
        try {
            Files.deleteIfExists(safeResolve(relativePath));
        } catch (IOException e) {
            throw new BusinessException("文件删除失败: " + e.getMessage());
        }
    }

    @Override
    public String getAccessUrl(String objectKey) {
        return "/api/file/download/" + objectKey;
    }

    @Override
    public File resolveFile(String objectKey) {
        return safeResolve(objectKey).toFile();
    }

    /**
     * 把相对路径解析成 uploads 目录内的绝对路径。
     *
     * <p>防御路径穿越：{@code ../../application.yaml} 之类的输入必须被拒绝，
     * 否则 {@code /api/file/download/**} 会变成任意文件读取入口。
     */
    private Path safeResolve(String relativePath) {
        Path base = Paths.get(localPath).toAbsolutePath().normalize();
        Path resolved = base.resolve(relativePath).normalize();
        if (!resolved.startsWith(base)) {
            throw new BusinessException("非法的文件路径");
        }
        return resolved;
    }

    private String extractSuffix(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf("."));
    }

    private String parseRelativePath(String fileUrl) {
        if (fileUrl == null || fileUrl.isEmpty()) {
            return null;
        }
        String prefix = "/api/file/download/";
        if (fileUrl.startsWith(prefix)) {
            return fileUrl.substring(prefix.length());
        }
        if (fileUrl.startsWith("http://") || fileUrl.startsWith("https://")) {
            int idx = fileUrl.indexOf("/", fileUrl.indexOf("://") + 3);
            if (idx > 0) {
                return fileUrl.substring(idx + 1);
            }
        }
        return null;
    }
}
