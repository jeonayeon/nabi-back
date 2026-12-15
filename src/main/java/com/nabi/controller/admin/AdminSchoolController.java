package com.nabi.controller.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.JokboDto;
import com.nabi.dto.SchoolDto;
import com.nabi.service.admin.AdminSchoolService;
import com.nabi.util.PageInfo;



@RestController
public class AdminSchoolController {
	
	@Autowired
	private AdminSchoolService adminSchoolService;
	
	
	// 1. 
	@PostMapping("/admin/schoolList")
	public ResponseEntity<Map<String, Object>> schoolList(@RequestParam(name="keyword", required=false) String keyword,
														  @RequestParam(name="address", required=false) String address,
														  @RequestParam(name="schoolLevel", required=false) String schoolLevel,
														  @RequestParam(name="schoolType", required=false) String schoolType,
														  @RequestParam(name="page", required=false, defaultValue="1") Integer page) {
		
		Map<String, Object> result = new HashMap<>();
		PageInfo pageInfo = new PageInfo(page);
		
		try {
			List<SchoolDto> schoolList = adminSchoolService.schoolList(keyword, address, schoolLevel, schoolType, pageInfo);
			
			result.put("schoolList", schoolList);
			result.put("keyword", keyword);
			result.put("schoolLevel", schoolLevel);
			result.put("schoolType", schoolType);
			result.put("pageInfo", pageInfo);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/admin/syncSchools")
	public ResponseEntity<Map<String, Object>> syncSchools() {
	    Map<String, Object> result = new HashMap<>();
	    try {
	        int count = adminSchoolService.syncSchoolsFromNeis();
	        result.put("success", true);
	        result.put("count", count);
	    } catch (Exception e) {
	        result.put("success", false);
	        result.put("message", e.getMessage());
	    }
	    return ResponseEntity.ok(result);
	}
	
	
	// 2.
	@PostMapping("/admin/schoolDetail")
	public ResponseEntity<Map<String, Object>> schoolDetail(@RequestParam(name="schoolId") Long schoolId) {
		
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			SchoolDto school = adminSchoolService.schoolDetail(schoolId);
			List<JokboDto> jokboList = adminSchoolService.jokboList(schoolId);
					
			result.put("school", school);
			result.put("jokboList", jokboList);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

}
