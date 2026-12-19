package com.hotel.system.controller;
import com.hotel.system.common.BusinessException;

import com.hotel.system.common.R;
import com.hotel.system.service.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Tag(name = "文件上传", description = "文件上传、批量上传、删除、下载")
@RestController
@RequestMapping("/api/file")
public class FileController {

    private static final Set<String> ALLOWED_EXTENSIONS = new HashSet<>(
            Arrays.asList("jpg", "jpeg", "png", "gif", "webp"));

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024L;

    private static final Set<String> IMAGE_MIME_TYPES = new HashSet<>(
            Arrays.asList("image/jpeg", "image/png", "image/gif", "image/webp"));

    @Autowired
    private FileStorageService fileStorageService;

    @Operation(summary = "单文件上传")
    @PostMapping("/upload")
    public R<String> upload(
            @Parameter(description = "上传文件") @RequestParam("file") MultipartFile file,
            @Parameter(description = "文件模块 avatar/room/hotel/comment") @RequestParam(defaultValue = "common") String module) {

        validateFile(file);

        try {
            String url = fileStorageService.upload(file, module);
            return R.success("上传成功", url);
        } catch (Exception e) {
            return R.error("上传失败: " + e.getMessage());
        }
    }

    @Operation(summary = "多文件批量上传（最多5张）")
    @PostMapping("/uploads")
    public R<List<String>> uploadBatch(
            @Parameter(description = "上传文件列表") @RequestParam("files") List<MultipartFile> files,
            @Parameter(description = "文件模块") @RequestParam(defaultValue = "common") String module) {

        if (files == null || files.isEmpty()) {
            return R.error("文件列表不能为空");
        }
        if (files.size() > 5) {
            return R.error("单次最多上传5个文件");
        }
        for (MultipartFile file : files) {
            validateFile(file);
        }

        try {
            List<String> urls = fileStorageService.uploadBatch(files, module);
            return R.success("上传成功", urls);
        } catch (Exception e) {
            return R.error("批量上传失败: " + e.getMessage());
        }
    }

    @Operation(summary = "删除文件")
    @com.hotel.system.annotation.RequiresPerm("hotel:manage")
    @DeleteMapping("/delete")
    public R<Void> delete(
            @Parameter(description = "文件完整URL") @RequestParam String fileUrl) {

        if (fileUrl == null || fileUrl.trim().isEmpty()) {
            return R.error("文件URL不能为空");
        }

        try {
            fileStorageService.delete(fileUrl);
            return R.success();
        } catch (Exception e) {
            return R.error("删除失败: " + e.getMessage());
        }
    }

    @Operation(summary = "下载/访问文件")
    @GetMapping("/download/**")
    public ResponseEntity<?> download(
            @Parameter(hidden = true) jakarta.servlet.http.HttpServletRequest request) {

        String requestUri = request.getRequestURI();
        String relativePath = requestUri.substring("/api/file/download/".length());

        // 本地存储：直接读取文件返回
        File file = fileStorageService.resolveFile(relativePath);
        if (file == null) {
            // 对象存储：重定向到公网地址
            HttpHeaders headers = new HttpHeaders();
            headers.setLocation(URI.create(fileStorageService.getAccessUrl(relativePath)));
            return new ResponseEntity<>(headers, HttpStatus.MOVED_PERMANENTLY);
        }

        if (!file.exists() || !file.isFile()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("文件不存在");
        }

        try {
            byte[] bytes = Files.readAllBytes(file.toPath());
            String contentType = Files.probeContentType(file.toPath());
            if (contentType == null) {
                contentType = "application/octet-stream";
            }
            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.CONTENT_TYPE, contentType);
            headers.add(HttpHeaders.CACHE_CONTROL, "max-age=86400");
            return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("文件读取失败: " + e.getMessage());
        }
    }

    // ========== 校验方法 ==========

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("文件不能为空");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException("文件大小不能超过10MB");
        }

        String originName = file.getOriginalFilename();
        if (originName == null || !originName.contains(".")) {
            throw new BusinessException("无法识别文件类型");
        }

        String suffix = originName.substring(originName.lastIndexOf(".") + 1).toLowerCase();
        if (!ALLOWED_EXTENSIONS.contains(suffix)) {
            throw new BusinessException("不支持的文件类型: ." + suffix + "，仅允许 jpg/jpeg/png/gif/webp");
        }

        // 校验 Content-Type
        String contentType = file.getContentType();
        if (contentType == null || !IMAGE_MIME_TYPES.contains(contentType.toLowerCase())) {
            throw new BusinessException("文件MIME类型异常: " + contentType);
        }

        // 校验魔术数字（WebP 需要读到第 12 个字节，故缓冲区取 12）
        try (java.io.InputStream is = file.getInputStream()) {
            byte[] header = new byte[12];
            int read = is.readNBytes(header, 0, header.length);
            if (!isValidImageHeader(header, read)) {
                throw new BusinessException("文件格式校验失败，请上传真实的图片文件");
            }
        } catch (java.io.IOException e) {
            throw new BusinessException("文件读取异常");
        }
    }

    private boolean isValidImageHeader(byte[] header, int length) {
        if (length < 4) {
            return false;
        }
        // JPEG: FF D8 FF
        if (header[0] == (byte) 0xFF && header[1] == (byte) 0xD8 && header[2] == (byte) 0xFF) {
            return true;
        }
        // PNG: 89 50 4E 47
        if (header[0] == (byte) 0x89 && header[1] == (byte) 0x50
                && header[2] == (byte) 0x4E && header[3] == (byte) 0x47) {
            return true;
        }
        // GIF: 47 49 46 38 (GIF8)
        if (header[0] == (byte) 0x47 && header[1] == (byte) 0x49
                && header[2] == (byte) 0x46 && header[3] == (byte) 0x38) {
            return true;
        }
        // WebP: 52 49 46 46 ... 57 45 42 50 (RIFF....WEBP) —— 需要 12 字节
        if (length >= 12
                && header[0] == (byte) 0x52 && header[1] == (byte) 0x49
                && header[2] == (byte) 0x46 && header[3] == (byte) 0x46
                && header[8] == (byte) 0x57 && header[9] == (byte) 0x45
                && header[10] == (byte) 0x42 && header[11] == (byte) 0x50) {
            return true;
        }
        return false;
    }
}
