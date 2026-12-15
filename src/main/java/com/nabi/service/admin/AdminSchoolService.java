package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.JokboDto;
import com.nabi.dto.SchoolDto;
import com.nabi.util.PageInfo;



public interface AdminSchoolService {
	
	// 1. 
	List<SchoolDto> schoolList(String keyword, String address, String schoolLevel, String schoolType, PageInfo pageInfo) throws Exception;

	int syncSchoolsFromNeis() throws Exception;
	
	// 2. 
	SchoolDto schoolDetail(Long schoolId) throws Exception;
	List<JokboDto> jokboList(Long schoolId) throws Exception;
}
