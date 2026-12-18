package com.nabi.util;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Locale;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Base64;

@Component
public class FileValidationUtil {

    // 이미지 최대 가로 및 세로 크기
    private static final int MAX_IMAGE_WIDTH = 8000;
    private static final int MAX_IMAGE_HEIGHT = 8000;

    // 이미지 최대 전체 픽셀 수 (2,000만 픽셀)
    private static final long MAX_IMAGE_PIXELS = 20000000L;
    
    // 개별 PDF 및 전체 PDF 최대 페이지 수
    private static final int MAX_PDF_PAGE_COUNT = 10;

	 // ========================================
	 // 1. 실제 파일 내용 검증
	 // ========================================
    public int validateFile(MultipartFile file) {

	     // 파일 존재 여부 확인
	     if (file == null || file.isEmpty()) {
	         throw new IllegalArgumentException("파일이 없습니다.");
	     }
	
	     // 원본 파일명 확인
	     String originalName = file.getOriginalFilename();
	
	     if (originalName == null || originalName.isBlank()) {
	         throw new IllegalArgumentException("파일명이 없습니다.");
	     }
	
	     // 확장자 확인
	     int dotIndex = originalName.lastIndexOf(".");
	
	     if (dotIndex < 0) {
	         throw new IllegalArgumentException("확장자가 없습니다.");
	     }
	
	     String extension = originalName.substring(dotIndex).toLowerCase(Locale.ROOT);
	
	     // 파일 유형별 검증
	     switch (extension) {
	
	         case ".jpg":
	         case ".jpeg":
	         case ".png":
	
		         validateImage(file, extension);
		
		         // 이미지는 PDF 페이지 수에 포함하지 않음
		         return 0;
	
	         case ".pdf":
	
	             // 검증된 PDF의 페이지 수 반환
	             return validatePdf(file);
	
	         default: throw new IllegalArgumentException( "지원하지 않는 파일 형식입니다.");
     	}
 	}


    // ========================================
    // 2. 실제 이미지 내용 검증
    // ========================================
    private void validateImage(
            MultipartFile file, String extension) {

        try (InputStream inputStream = file.getInputStream();
             ImageInputStream imageStream =
                     ImageIO.createImageInputStream(inputStream)) {

            // 이미지 판독 가능 여부 확인
            if (imageStream == null) {
                throw new IllegalArgumentException(
                        "정상적인 이미지 파일이 아닙니다.");
            }

            Iterator<ImageReader> readers =
                    ImageIO.getImageReaders(imageStream);

            if (!readers.hasNext()) {
                throw new IllegalArgumentException(
                        "정상적인 이미지 파일이 아닙니다.");
            }

            ImageReader reader = readers.next();

            try {

                reader.setInput(imageStream);

                // 실제 이미지 형식 확인
                String actualFormat = reader.getFormatName()
                        .toLowerCase(Locale.ROOT);

                boolean validFormat;

                if (extension.equals(".png")) {

                    validFormat = actualFormat.equals("png");

                } else {

                    validFormat = actualFormat.equals("jpeg")
                            || actualFormat.equals("jpg");
                }

                // 확장자와 실제 파일 형식 비교
                if (!validFormat) {
                    throw new IllegalArgumentException(
                            "파일 확장자와 실제 이미지 형식이 일치하지 않습니다.");
                }

                // 이미지 해상도 확인
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);

                long pixels = (long) width * height;

                if (width <= 0 || height <= 0
                        || width > MAX_IMAGE_WIDTH
                        || height > MAX_IMAGE_HEIGHT
                        || pixels > MAX_IMAGE_PIXELS) {

                    throw new IllegalArgumentException(
                            "이미지 해상도 제한을 초과했습니다.");
                }

                // 실제 이미지 데이터 판독
                BufferedImage image = reader.read(0);

                if (image == null) {
                    throw new IllegalArgumentException(
                            "정상적인 이미지 파일이 아닙니다.");
                }

                // 이미지 메모리 자원 정리
                image.flush();

            } finally {

                reader.dispose();
            }

        } catch (IOException e) {

            throw new IllegalArgumentException(
                    "손상되었거나 정상적인 이미지 파일이 아닙니다.", e);
        }
    }

	 // ========================================
	 // 3. 실제 PDF 내용 및 페이지 수 검증
	 // ========================================
	 private int validatePdf(MultipartFile file) {
	
	     try (PDDocument document =
	             Loader.loadPDF(file.getBytes())) {
	
	         // 암호화된 PDF 차단
	         if (document.isEncrypted()) {
	             throw new IllegalArgumentException(
	                     "암호화된 PDF 파일은 업로드할 수 없습니다.");
	         }
	
	         // PDF 페이지 수 확인
	         int pageCount = document.getNumberOfPages();
	
	         // 빈 PDF 차단
	         if (pageCount <= 0) {
	             throw new IllegalArgumentException(
	                     "내용이 없는 PDF 파일입니다.");
	         }
	
	         // 개별 PDF 페이지 수 제한
	         if (pageCount > MAX_PDF_PAGE_COUNT) {
	             throw new IllegalArgumentException(
	                     "PDF 파일은 최대 " + MAX_PDF_PAGE_COUNT
	                             + "페이지까지 업로드할 수 있습니다.");
	         }
	
	         // 검증된 PDF 페이지 수 반환
	         return pageCount;
	
	     } catch (IOException e) {
	
	         throw new IllegalArgumentException(
	                 "손상되었거나 읽을 수 없는 PDF 파일입니다.", e);
	     }
	 }
    
	 // ========================================
	 // 4. 중복 파일 검증
	 // ========================================
	 public void validateDuplicateFiles(List<MultipartFile> files) {
	
	     // 파일이 1개 이하라면 중복 검사 생략
	     if (files == null || files.size() <= 1) {
	         return;
	     }
	
	     // 파일 해시값을 저장할 Set
	     Set<String> fileHashes = new HashSet<>();
	
	     for (MultipartFile file : files) {
	
	         try {
	
	             // SHA-256 해시 객체 생성
	             MessageDigest digest =
	                     MessageDigest.getInstance("SHA-256");
	
	             // 실제 파일 데이터를 기반으로 해시값 생성
	             byte[] hashBytes = digest.digest(file.getBytes());
	
	             // 해시값을 문자열로 변환
	             String fileHash = Base64.getEncoder()
	                     .encodeToString(hashBytes);
	
	             // 동일한 해시값이 이미 존재하는 경우
	             if (!fileHashes.add(fileHash)) {
	
	                 throw new IllegalArgumentException(
	                         "동일한 파일을 중복하여 업로드할 수 없습니다.");
	             }
	
	         } catch (IOException e) {
	
	             throw new IllegalArgumentException(
	                     "파일 내용을 확인할 수 없습니다.", e);
	
	         } catch (NoSuchAlgorithmException e) {
	
	             throw new IllegalStateException(
	                     "파일 중복 검증 중 오류가 발생했습니다.", e);
	         }
	     }
	 }
	 
	// ========================================
	// 5. 전체 PDF 페이지 수 검증
	// ========================================
	public void validateTotalPdfPages(int totalPageCount) {
		if (totalPageCount > MAX_PDF_PAGE_COUNT) {
			throw new IllegalArgumentException(
	           "전체 PDF 페이지 수는 최대 "
	        		   + MAX_PDF_PAGE_COUNT
		               + "페이지까지 허용됩니다.");
		   }
	}
}