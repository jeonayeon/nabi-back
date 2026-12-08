package com.nabi.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;

@Component
public class FileStorageUtil {

    // application.properties에 설정된 파일 저장 경로
    @Value("${file.upload-dir}")
    private String uploadDir;


    // ========================================
    // 1. 파일 저장
    // ========================================
    public String saveFile(MultipartFile file) throws IOException {

        // 파일 존재 여부 확인
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("파일이 없습니다.");
        }

        // 원본 파일명 가져오기
        String originalName = file.getOriginalFilename();

        if (originalName == null || originalName.isBlank()) {
            throw new IllegalArgumentException("파일명이 없습니다.");
        }

        // 파일 확장자 확인
        int dotIndex = originalName.lastIndexOf(".");

        if (dotIndex < 0) {
            throw new IllegalArgumentException("확장자가 없습니다.");
        }

        String extension = originalName.substring(dotIndex)
                .toLowerCase(Locale.ROOT);

        // 허용 파일 형식 검증
        if (!extension.equals(".jpg")
                && !extension.equals(".jpeg")
                && !extension.equals(".png")
                && !extension.equals(".pdf")) {

            throw new IllegalArgumentException(
                    "지원하지 않는 파일 형식입니다.");
        }

        // 중복되지 않는 고유 파일명 생성
        String storageKey = UUID.randomUUID().toString()
                + extension;

        // 파일 저장 경로 설정
        Path directory = Paths.get(uploadDir)
                .toAbsolutePath()
                .normalize();

        // 저장 폴더가 없으면 자동 생성
        Files.createDirectories(directory);

        // 실제 파일 저장 경로
        Path filePath = directory.resolve(storageKey);

        // 실제 파일 저장
        try {
            file.transferTo(filePath.toFile());

        } catch (IOException | RuntimeException e) {

            // 저장 도중 실패한 파일 정리
            try {
                Files.deleteIfExists(filePath);
            } catch (IOException cleanupError) {
                e.addSuppressed(cleanupError);
            }

            throw e;
        }

        // DB에 저장할 고유 파일명 반환
        return storageKey;
    }


    // ========================================
    // 2. 파일 삭제
    // ========================================
    public void deleteFile(String storageKey) throws IOException {

        // 삭제할 파일명 확인
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }

        // 파일 저장 경로 설정
        Path directory = Paths.get(uploadDir)
                .toAbsolutePath()
                .normalize();

        // 삭제할 파일 경로
        Path filePath = directory.resolve(storageKey)
                .normalize();

        // 저장 폴더 외부의 파일 삭제 방지
        if (!directory.equals(filePath.getParent())) {
            throw new IllegalArgumentException(
                    "잘못된 파일 경로입니다.");
        }

        // 파일이 존재할 경우 삭제
        Files.deleteIfExists(filePath);
    }
    
	 // ========================================
	 // 3. 저장된 파일 경로 조회
	 // ========================================
	 public Path getFilePath(String storageKey) throws IOException {
	
	     // 저장된 파일명 검증
	     if (storageKey == null || storageKey.isBlank()) {
	         throw new IllegalArgumentException(
	                 "저장된 파일 정보가 없습니다.");
	     }
	
	     // UUID 기반 파일명 검증
	     if (!storageKey.matches(
	             "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-"
	             + "[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|jpeg|png|pdf)")) {
	
	         throw new IllegalArgumentException(
	                 "잘못된 저장 파일명입니다.");
	     }
	
	     // 파일 저장 폴더 경로
	     Path directory = Paths.get(uploadDir)
	             .toAbsolutePath()
	             .normalize();
	
	     // 실제 파일 경로
	     Path filePath = directory.resolve(storageKey)
	             .normalize();
	
	     // 저장 폴더 외부 접근 방지
	     if (!directory.equals(filePath.getParent())) {
	         throw new IllegalArgumentException(
	                 "잘못된 파일 경로입니다.");
	     }
	
	     // 실제 파일 존재 여부 확인
	     if (!Files.exists(filePath)
	             || !Files.isRegularFile(filePath)
	             || !Files.isReadable(filePath)) {
	
	         throw new IOException(
	                 "저장된 파일을 읽을 수 없습니다.");
	     }
	
	     // 심볼릭 링크를 통한 외부 파일 접근 방지
	     Path realDirectory = directory.toRealPath();
	     Path realFilePath = filePath.toRealPath();
	
	     if (!realDirectory.equals(realFilePath.getParent())) {
	         throw new IllegalArgumentException(
	                 "허용되지 않은 파일 경로입니다.");
	     }
	
	     return realFilePath;
	 }
	 
	// ========================================
	// 4. 저장된 파일 데이터 읽기
	// ========================================
	public byte[] readFile(String storageKey) throws IOException {

	    // 실제 저장 파일 경로 조회
	    Path filePath = getFilePath(storageKey);

	    // 파일 크기 재검증
	    if (Files.size(filePath) > 10L * 1024 * 1024) {

	        throw new IOException(
	                "저장된 파일이 최대 용량을 초과했습니다.");
	    }

	    // 실제 파일 데이터를 byte 배열로 반환
	    return Files.readAllBytes(filePath);
	}
	
	// ========================================
	// 5. 원본 파일 Resource 조회
	// ========================================
	public Resource loadFile(String storageKey) throws IOException {

	    // 실제 저장 파일 경로 조회
	    Path filePath = getFilePath(storageKey);

	    // 파일을 Resource 객체로 변환
	    Resource resource = new UrlResource(filePath.toUri());

	    // 파일 접근 가능 여부 확인
	    if (!resource.exists() || !resource.isReadable()) {

	        throw new IOException(
	                "원본 파일을 불러올 수 없습니다.");
	    }

	    return resource;
	}
}