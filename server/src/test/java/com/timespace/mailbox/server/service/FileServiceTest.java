package com.timespace.mailbox.server.service;

import com.timespace.mailbox.server.common.BizException;
import com.timespace.mailbox.server.entity.Capsule;
import com.timespace.mailbox.server.entity.MediaFile;
import com.timespace.mailbox.server.mapper.CapsuleMapper;
import com.timespace.mailbox.server.mapper.MediaFileMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * 鉴权文件流单测（AC-009 / AC-014 服务端侧）：
 * Token 由拦截器负责，本测试覆盖文件归属校验与胶囊封印状态校验。
 */
@ExtendWith(MockitoExtension.class)
class FileServiceTest {

    @Mock
    private MediaFileMapper mediaFileMapper;
    @Mock
    private CapsuleMapper capsuleMapper;

    @TempDir
    Path tempDir;

    private FileService fileService;

    @BeforeEach
    void setUp() {
        fileService = new FileService(mediaFileMapper, capsuleMapper);
        ReflectionTestUtils.setField(fileService, "storagePath", tempDir.toString());
        fileService.init();
    }

    private MediaFile file(long id, long ownerId, Long capsuleId) {
        MediaFile f = new MediaFile();
        f.setId(id);
        f.setUserId(ownerId);
        f.setCapsuleId(capsuleId);
        f.setStoragePath(ownerId + "/" + id + ".jpg");
        f.setMimeType("image/jpeg");
        return f;
    }

    private void writeFile(long ownerId, long id, byte[] bytes) throws IOException {
        Path p = tempDir.resolve(ownerId + "/" + id + ".jpg");
        Files.createDirectories(p.getParent());
        Files.write(p, bytes);
    }

    @Test
    void downloadCrossAccountIsRejectedWith4030() throws IOException {
        when(mediaFileMapper.selectById(9L)).thenReturn(file(9L, 2L, null));
        writeFile(2L, 9L, new byte[]{1, 2, 3});

        BizException ex = assertThrows(BizException.class, () -> fileService.download(1L, 9L));

        assertEquals(4030, ex.getCode());
    }

    @Test
    void downloadFileOfSealedCapsuleIsRejectedWith4030() throws IOException {
        when(mediaFileMapper.selectById(9L)).thenReturn(file(9L, 1L, 100L));
        Capsule sealed = new Capsule();
        sealed.setId(100L);
        sealed.setUserId(1L);
        sealed.setStatus(0);
        when(capsuleMapper.selectById(100L)).thenReturn(sealed);
        writeFile(1L, 9L, new byte[]{1, 2, 3});

        BizException ex = assertThrows(BizException.class, () -> fileService.download(1L, 9L));

        assertEquals(4030, ex.getCode());
    }

    @Test
    void downloadFileOfUnlockedCapsuleReturnsBytes() throws IOException {
        byte[] bytes = "fake-image-bytes".getBytes(StandardCharsets.UTF_8);
        when(mediaFileMapper.selectById(9L)).thenReturn(file(9L, 1L, 100L));
        Capsule opened = new Capsule();
        opened.setId(100L);
        opened.setUserId(1L);
        opened.setStatus(1);
        when(capsuleMapper.selectById(100L)).thenReturn(opened);
        writeFile(1L, 9L, bytes);

        FileService.FileDownload download = fileService.download(1L, 9L);

        assertArrayEquals(bytes, download.bytes());
        assertEquals("image/jpeg", download.mimeType());
    }

    @Test
    void downloadTempFileOwnedBySelfIsAllowed() throws IOException {
        byte[] bytes = new byte[]{9, 8, 7};
        when(mediaFileMapper.selectById(9L)).thenReturn(file(9L, 1L, null));
        writeFile(1L, 9L, bytes);

        FileService.FileDownload download = fileService.download(1L, 9L);

        assertArrayEquals(bytes, download.bytes());
    }

    @Test
    void downloadMissingRecordOrMissingDiskFileReturns4040() throws IOException {
        when(mediaFileMapper.selectById(9L)).thenReturn(null);
        BizException notFound = assertThrows(BizException.class, () -> fileService.download(1L, 9L));
        assertEquals(4040, notFound.getCode());

        when(mediaFileMapper.selectById(10L)).thenReturn(file(10L, 1L, null));
        BizException missingDisk = assertThrows(BizException.class, () -> fileService.download(1L, 10L));
        assertEquals(4040, missingDisk.getCode());
    }

    @Test
    void bindImageOfAnotherUserIsRejectedWith4030() {
        when(mediaFileMapper.selectById(9L)).thenReturn(file(9L, 2L, null));

        BizException ex = assertThrows(BizException.class, () -> fileService.ensureBindable(1L, 9L));

        assertEquals(4030, ex.getCode());
    }
}
