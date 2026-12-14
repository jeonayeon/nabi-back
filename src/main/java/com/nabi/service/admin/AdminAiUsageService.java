package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.AiCallLogDto;
import com.nabi.dto.AiUsageDto;
import com.nabi.util.PageInfo;

public interface AdminAiUsageService {
	
	List<AiUsageDto> aiUsageList() throws Exception;

	List<AiCallLogDto> aiErrorList(Integer page) throws Exception;
	PageInfo aiUsagePageInfo(Integer page) throws Exception;
	
	void aiErrorResolve(Long callId, String memo) throws Exception;
}
