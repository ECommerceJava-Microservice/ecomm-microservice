package com.ecomm.productservice.file.service.impl;

import com.ecomm.productservice.file.dto.response.FileResponse;
import com.ecomm.productservice.file.exception.InvalidFileException;
import com.ecomm.productservice.file.service.FileService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@ConditionalOnProperty(name = "file.storage.provider", havingValue = "local")
public class LocalFileServiceImpl implements FileService {

    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp");

    private static final long MAX_SIZE = 5 * 1024 * 1024;

    @Override
    public FileResponse uploadImage(String path, MultipartFile file) {
        validateFile(file);
        String fileName = UUID.randomUUID() + EXTENSIONS.get(file.getContentType());
        try {
            File folder = new File(path);
            if (!folder.exists() && !folder.mkdirs()) {
                throw new RuntimeException("Qovluq yaradıla bilmədi: " + path);
            }

            Files.copy(file.getInputStream(), Paths.get(path).resolve(fileName));

            return new FileResponse(fileName, path + File.separator + fileName);

        } catch (IOException e) {
            throw new RuntimeException("Fayl lokal diskə yazılarkən xəta: " + e.getMessage());
        }
    }

    @Override
    public void deleteImage(String fileId) {
        if (fileId == null || fileId.isBlank()) return;
        try {
            Files.deleteIfExists(Paths.get(fileId));
            log.info("Lokal fayl silindi: {}", fileId);
        } catch (IOException e) {
            log.warn("Lokal fayl silinə bilmədi: {}", e.getMessage());
        }
    }

    private void validateFile(MultipartFile file) {
        if (file.isEmpty()) {
            throw new InvalidFileException("Fayl boşdur");
        }
        if (file.getContentType() == null || !EXTENSIONS.containsKey(file.getContentType())) {
            throw new InvalidFileException("Yalnız JPEG, PNG və WebP formatları qəbul edilir");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new InvalidFileException("Faylın ölçüsü 5MB-dan çox ola bilməz");
        }
    }
}