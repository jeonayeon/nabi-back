package com.nabi.service.admin;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.nabi.dto.AdmissionResultDto;
import com.nabi.entity.AdmissionResult;
import com.nabi.repository.AdmissionResultRepository;
import com.nabi.util.PageInfo;


@Service
public class AdminCertServiceImpl implements AdminCertService {

	
	@Autowired
	private AdmissionResultRepository admissionResultRepository;
	
	private static final int PAGE_SIZE = 10;
	
	// 1.
	@Override
	public List<AdmissionResultDto> certList(int page) throws Exception {
		
	    Pageable pageable = PageRequest.of(page - 1, PAGE_SIZE, Sort.by("createdAt").descending());
		List<AdmissionResult> certList = admissionResultRepository.findAll(pageable).getContent();

		return certList.stream()
					   .map(AdmissionResult::toDto)
					   .collect(Collectors.toList());
	}

	@Override
	public PageInfo certPageInfo(int page) throws Exception {

		long totalCount = admissionResultRepository.count();
	    return PageInfo.of(page, PAGE_SIZE, totalCount);
	}

	
	
	// 2. 
	@Override
	public AdmissionResultDto certDetail(Long proofId) throws Exception {
		
		AdmissionResult certDetail = admissionResultRepository.findById(proofId).orElseThrow(()->new Exception("존재하지 않는 합격건입니다."));
		
		return certDetail.toDto();
	}

}
