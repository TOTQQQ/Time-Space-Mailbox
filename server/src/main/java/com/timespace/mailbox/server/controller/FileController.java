package com.timespace.mailbox.server.controller;

import com.timespace.mailbox.server.common.ApiResponse;
import com.timespace.mailbox.server.config.AuthInterceptor;
import com.timespace.mailbox.server.service.FileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> upload(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(fileService.upload(userId, file));
    }

    /**
     * 鉴权图片流：成功直接输出图片二进制；失败返回统一 JSON 业务码（4010/4030/4040）。
     */
    @GetMapping("/{fileId}")
    public ResponseEntity<byte[]> download(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @PathVariable long fileId) {
        FileService.FileDownload download = fileService.download(userId, fileId);
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(download.mimeType());
        } catch (RuntimeException e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentLength(download.bytes().length)
                .body(download.bytes());
    }
}
