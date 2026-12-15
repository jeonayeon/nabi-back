package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.JokboDto;
import com.nabi.util.PageInfo;



public interface AdminJokboService {
	
	// 1.
	List<JokboDto> jokboList(Integer page) throws Exception;
	PageInfo jokboPageInfo(Integer page) throws Exception;
	
	// 2. 
	JokboDto jokboDetail(Long jokboId) throws Exception;

	// 3.
	Long jokboReject(Long jokboId, String rejectReason) throws Exception;
	Long jokboApprove(Long jokboId, Long point) throws Exception;
}
