package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.AdmissionResultDto;
import com.nabi.util.PageInfo;

public interface AdminCertService {
	
	List<AdmissionResultDto> certList(int page) throws Exception;
	PageInfo certPageInfo(int page) throws Exception;
	AdmissionResultDto certDetail(Long proofId) throws Exception;

}
