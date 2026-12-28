package com.ecomm.productservice.file.service.impl;

import com.ecomm.productservice.file.dto.response.FileResponse;
import com.ecomm.productservice.file.exception.InvalidFileException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalFileServiceImplTest {

    private final LocalFileServiceImpl fileService = new LocalFileServiceImpl();

    @TempDir
    Path tempDir;

    @Test
    void uploadImage_shouldThrowInvalidFile_whenFileIsEmpty() {
        MockMultipartFile file = new MockMultipartFile("image", "photo.png", "image/png", new byte[0]);

        assertThatThrownBy(() -> fileService.uploadImage(tempDir.toString(), file))
                .isInstanceOf(InvalidFileException.class);
    }

    @Test
    void uploadImage_shouldThrowInvalidFile_whenTypeIsNotImage() {
        MockMultipartFile file = new MockMultipartFile("image", "notes.txt", "text/plain", "salam".getBytes());

        assertThatThrownBy(() -> fileService.uploadImage(tempDir.toString(), file))
                .isInstanceOf(InvalidFileException.class);
    }

    @Test
    void uploadImage_shouldSaveFile_whenImageIsValid() throws Exception {
        // given
        MockMultipartFile file = new MockMultipartFile("image", "photo.png", "image/png", new byte[]{1, 2, 3});

        // when
        FileResponse response = fileService.uploadImage(tempDir.toString(), file);

        // then
        assertThat(response.fileUrl()).endsWith(".png");
        assertThat(Files.exists(tempDir.resolve(response.fileUrl()))).isTrue();
    }

    @Test
    void uploadImage_shouldUseContentTypeExtension_whenFileNameHasNoDot() {
        // given
        MockMultipartFile file = new MockMultipartFile("image", "photo", "image/jpeg", new byte[]{1, 2, 3});

        // when
        FileResponse response = fileService.uploadImage(tempDir.toString(), file);

        // then
        assertThat(response.fileUrl()).endsWith(".jpg");
    }
}
