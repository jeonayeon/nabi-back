package com.nabi.util;

import java.io.ByteArrayOutputStream; // pdf 데이터를 메모리에 저장
import java.io.File; // 이미지 파일에 접근
import java.util.List; // 여러 이미지 파일을 목록으로 관리

import org.apache.pdfbox.pdmodel.PDDocument; // pdf 문서 생성 및 관리
import org.apache.pdfbox.pdmodel.PDPage; // pdf의 한 페이지 생성
import org.apache.pdfbox.pdmodel.PDPageContentStream; // pdf 페이지에 이미지나 내용 그리는 도구
import org.apache.pdfbox.pdmodel.common.PDRectangle; // pdf 페이지 크기 설정
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject; // 이미지 파일을 pdf에 삽입할 수 있는 형태로 변환

// PDFBox 라이브러리를 사용 - 자바에서 PDF 파일을 생성하거나 읽고 수정할 수 있도록 도와줌
// 이미지 파일 여러 장 → PDF 한 파일 (한 장 = 한 쪽, A4에 맞춰 가운데 배치)
public class PdfUtil {

	// PDF의 실제 데이터를 바이트 배열로 반환
	public static byte[] imagesToPdf(List<File> images) throws Exception {
		// 1. pdf 문서 만드는 과정
		try (PDDocument doc = new PDDocument()) {
			for (File f : images) { // 이미지 개수만큼 반복
				// 이미지를 PDF에 삽입할 수 있도록 변환
				// doc - 이미지 넣을 pdf 문서, img - 변환된 이미지 객체, f - 반복 중인 이미지 파일
				PDImageXObject img = PDImageXObject.createFromFileByContent(f, doc);

				// A4 한 쪽에 비율 유지하며 꽉 차게 - 가로·세로 중 더 작은 배율로
				PDRectangle a4 = PDRectangle.A4;
				// 이미지 비율 설정 - 원래 비율 유지하면서 a4에 들어가도록
				// Math.min(가로 비율, 세로 비율) - a4 비율/이미지 비율, 둘 중 더 작은 값으로
				float scale = Math.min(a4.getWidth() / img.getWidth(), a4.getHeight() / img.getHeight());
				// 조절된 이미지 크기 계산
				float w = img.getWidth() * scale;
				float h = img.getHeight() * scale;

				// pdf 페이지 생성
				// a4 크기의 빈 페이지 생성
				PDPage page = new PDPage(a4);
				doc.addPage(page); // 생성한 페이지를 pdf 문서에 추가, 반복하는 만큼
				// pdf 페이지에 내용 그리는 도구 생성
				try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
					// 가운데 놓기 - 남는 여백을 양쪽에 반씩
					// drawImage(이미지, x좌표, y좌표, 가로크기, 세로크기);
					cs.drawImage(img, (a4.getWidth() - w) / 2, (a4.getHeight() - h) / 2, w, h);
				}
			}
			// PDF 데이터를 메모리에 저장 - 다른 파일 저장처럼 폴더에 저장하지 않음
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			doc.save(out);
			// doc.save(new File("C:/dupload/jokbo.pdf")); - 서버 폴더에 남기려면
			return out.toByteArray(); // PDF 데이터 반환 - 바이트 배열로 변환해서 반환
		}
	}
}