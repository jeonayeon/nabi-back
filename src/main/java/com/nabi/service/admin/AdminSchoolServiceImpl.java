package com.nabi.service.admin;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.dto.JokboDto;
import com.nabi.dto.SchoolDto;
import com.nabi.entity.Jokbo;
import com.nabi.entity.School;
import com.nabi.repository.JokboRepository;
import com.nabi.repository.SchoolRepository;
import com.nabi.repository.admin.AdminSchoolRepository;
import com.nabi.util.PageInfo;



@Service
public class AdminSchoolServiceImpl implements AdminSchoolService {

	
	@Autowired
	private SchoolRepository schoolRepository;
	
	@Autowired
	private AdminSchoolRepository adminSchoolRepository;
	
	@Autowired
	private JokboRepository jokboRepository;
	
	private static final int PAGE_SIZE = 10;
	
	
	
	
	// 1. 
	@Override
	public List<SchoolDto> schoolList(String keyword, String address, String schoolLevel, String schoolType,
									  PageInfo pageInfo) throws Exception {
		
		
        // 1. 총 건수
        Long totalCount = adminSchoolRepository.findSchoolCount(keyword, address, schoolLevel, schoolType);

        // 2. pageInfo 채우기 (allPage, startPage, endPage, totalCount)
        PageInfo calc = PageInfo.of(pageInfo.getCurPage(), PAGE_SIZE, totalCount);
        pageInfo.setAllPage(calc.getAllPage());
        pageInfo.setStartPage(calc.getStartPage());
        pageInfo.setEndPage(calc.getEndPage());
        pageInfo.setTotalCount(calc.getTotalCount());

        // 3. 목록 조회 (모두 가져오면 낭비니깐 해당하는 페이지 정보만 limit 짤라서 가져옴)
        PageRequest pageRequest = PageRequest.of(pageInfo.getCurPage() - 1, PAGE_SIZE);
        return adminSchoolRepository.findSchoolListByPaging(keyword, address, schoolLevel, schoolType, pageRequest);
	}

	
	
	
	
	@Value("${neis.api.key}")
	private String neisApiKey;

	@Override
	public int syncSchoolsFromNeis() throws Exception {
	    RestTemplate restTemplate = new RestTemplate();
	    ObjectMapper mapper = new ObjectMapper();
	    int totalSaved = 0;
	    int pIndex = 1;

	    while (true) {
	        String url = "https://open.neis.go.kr/hub/schoolInfo"
	                + "?KEY=" + neisApiKey
	                + "&Type=json"
	                + "&pIndex=" + pIndex
	                + "&pSize=100"
	                + "&LCTN_SC_NM=서울특별시";

	        String response = restTemplate.getForObject(url, String.class);
	        JsonNode root = mapper.readTree(response);

	        JsonNode schoolInfo = root.path("schoolInfo");
	        if (schoolInfo.isMissingNode() || schoolInfo.size() < 2) break;

	        JsonNode rows = schoolInfo.get(1).path("row");
	        if (rows.isMissingNode() || !rows.isArray() || rows.size() == 0) break;

	        for (JsonNode row : rows) {
	            String kind = row.path("SCHUL_KND_SC_NM").asText("");
	            if (!kind.equals("중학교") && !kind.equals("고등학교")) continue;

	            String schoolCode = row.path("SD_SCHUL_CODE").asText("");
	            String officeCode = row.path("ATPT_OFCDC_SC_CODE").asText("");

	            School school = schoolRepository.findBySchoolCodeAndOfficeCode(schoolCode, officeCode)
	                    .orElse(new School());

	            school.setName(row.path("SCHUL_NM").asText(""));
	            school.setSchoolLevel(convertLevel(kind));
	            school.setSchoolType(row.path("HS_SC_NM").asText(null));
	            school.setRegion(row.path("LCTN_SC_NM").asText(""));
	            school.setAddress(row.path("ORG_RDNMA").asText(""));
	            school.setSchoolCode(schoolCode);
	            school.setOfficeCode(officeCode);

	            schoolRepository.save(school);
	            totalSaved++;
	        }

	        pIndex++;
	    }

	    return totalSaved;
	}

	private String convertLevel(String neisLevel) {
	    switch (neisLevel) {
	        case "중학교": return "MIDDLE";
	        case "고등학교": return "HIGH";
	        default: return "ETC";
	    }
	}

	
	// 2. 
	@Override
	public SchoolDto schoolDetail(Long schoolId) throws Exception {
	
		School school = schoolRepository.findById(schoolId).orElseThrow(()->new Exception("존재하지 않는 학교입니다."));
		
		return school.toDto();
	}

	@Override
	public List<JokboDto> jokboList(Long schoolId) throws Exception {
		
		List<Jokbo> jokboList = jokboRepository.findBySchool_SchoolId(schoolId);
		
		return  jokboList.stream()
					     .map(Jokbo::toDto)
						 .collect(Collectors.toList());
	}
}
