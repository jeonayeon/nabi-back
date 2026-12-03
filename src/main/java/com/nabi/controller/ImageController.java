package com.nabi.controller;

import java.io.File;
import java.io.FileInputStream;

import javax.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.FileCopyUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ImageController {
	
	@Value("${pupload}")
	private String pupload; // 프로필 사진
	
	@GetMapping("/image/{type}")
	public void imageView(@RequestParam("filename") String filename,
			@PathVariable String type, HttpServletResponse response) {
		
		try {
			if (filename.contains("..")) return;
			String upload = null; // 처음엔 "폴더 없음"으로 시작
			if(type.equals("pupload")) upload = pupload; // pupload면 프로필 폴더
			if(upload == null) return; // 아는 종류가 아니면 끝
			
			File file = new File(upload, filename); 
			if(file.exists()) {
				FileInputStream fis = new FileInputStream(file);
				FileCopyUtils.copy(fis, response.getOutputStream());
				fis.close();
			}
		} catch(Exception e) {
			e.printStackTrace();
		}
	}
	
}
