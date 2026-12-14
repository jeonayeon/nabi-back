package com.nabi.service.admin;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.nabi.dto.AiCallLogDto;
import com.nabi.dto.AiUsageDto;
import com.nabi.entity.AiCallLog;
import com.nabi.repository.AiCallLogRepository;
import com.nabi.repository.admin.AdminAiUsageRepository;
import com.nabi.util.PageInfo;



@Service
public class AdminAiUsageServiceImpl implements AdminAiUsageService {

	
	@Autowired
	private AdminAiUsageRepository adminAiUsageRepository;
	
	@Autowired
	private AiCallLogRepository aiCallLogRepository;
	
	private static final int PAGE_SIZE = 10;
	
	
	@Override
	public List<AiUsageDto> aiUsageList() throws Exception {
		
		return adminAiUsageRepository.findUsageSummary();
	}



	@Override
	public List<AiCallLogDto> aiErrorList(Integer page) throws Exception {
		
		Pageable pageable = PageRequest.of(page-1, PAGE_SIZE, Sort.by("createdAt").descending());
		List<AiCallLog> aiErrorList = aiCallLogRepository.findAll(pageable).getContent();
		
		return aiErrorList.stream()
						.map(AiCallLog::toDto)
						.collect(Collectors.toList());
	}


	@Override
	public PageInfo aiUsagePageInfo(Integer page) throws Exception {
		
		long totalCount = aiCallLogRepository.count();
		return PageInfo.of(page, PAGE_SIZE, totalCount);
	}



	@Override
	public void aiErrorResolve(Long callId, String memo) throws Exception {
		
		AiCallLog aiError = aiCallLogRepository.findById(callId).orElseThrow(()->new Exception("존재하지 않는 에러건입니다."));
		
		aiError.setStatus("RESOLVED");
		aiError.setAdminMemo(memo);
		aiError.setResolvedAt(LocalDateTime.now());
		
		aiCallLogRepository.save(aiError);
	}

}
