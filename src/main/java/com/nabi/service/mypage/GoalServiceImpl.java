package com.nabi.service.mypage;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import javax.annotation.PostConstruct;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

@Service
public class GoalServiceImpl implements GoalService {

	// 서버 켜질 때 파일 읽어서 여기 담아둠 (DB 대신 메모리에)
	// 한 줄 = [구분, 학교, 학과, 계열, 지역]
	private List<String[]> list = new ArrayList<>();
	
	// @PostConstruct - 스프링이 이 객체를 만든 직후 한 번 실행
	@PostConstruct
	public void load() throws Exception {
		ClassPathResource resource = new ClassPathResource("data/univ_major.tsv");
		try (BufferedReader br = new BufferedReader(
				new InputStreamReader(
						resource.getInputStream(), StandardCharsets.UTF_8))) {
			br.readLine(); // 첫 줄은 제목줄이라 건너뛰기
			String line;
			while ((line = br.readLine()) != null) {
				String[] c = line.split("\t"); // 탭으로 칸 나누기
				if(c.length < 5) continue;
				list.add(c); // [0]구분 [1]학교 [2]학과 [3]계열 [4]지역
			}
		}
		System.out.println("[학교·학과 목록] " + list.size() + "줄 불러옴");
	}
	
	// 띄어쓰기 빼고 비교("한양 대" 라고 검색해도 "한양대학교" 나오도록)
	private String norm(String s) {
		return s == null ? "" : s.replace(" ", "");
	}
	
	
	// 학교 검색
	@Override
	public List<String> searchUniv(String keyword) throws Exception {
		// 1. 검색어 정리 → 사용자가 입력한 검색어의 공백 등을 정리하는 함수
		String k = norm(keyword);
		
		// 2. 검색어 비어있으면 검색 안함 - 모든 학교 나올 수 있어서
		if(k.isEmpty()) return new ArrayList<>();
		
		// 3. 학교 목록에서 검색어와 일치하는 학교 찾기
		return list.stream()
					// 4. 각 데이터에서 학교명만 가져오기
					.map(u -> u[1])
					// 5. 학교명에 검색어가 포함되어 있는지 확인하고 그것만 남김
					.filter(name -> norm(name).contains(k))
					// 6. 중복 학교 제거
					.distinct()
					// 7. 학교명 가나다 정렬
					.sorted()
					.limit(20)
					.collect(Collectors.toList());
	}
	
	// 학과 검색
	@Override
	public List<String> searchMajor(String keyword, String univ) throws Exception {
		// 1. 검색어 정리
	    // 사용자가 입력한 검색어의 공백 등을 정리
		String k = norm(keyword);
		
		// 2. 학교를 선택했는지 확인
	    // univ가 null이 아니고 공백만 입력한 것도 아니라면 true
		boolean hasUniv = univ != null && !univ.trim().isEmpty();
		
		// 3. 검색어도 없고 학교도 선택하지 않았다면 빈 목록 반환
	    // 검색 조건 없이 모든 학과를 가져오는 것을 방지
		if(k.isEmpty() && !hasUniv) return new ArrayList<>();
		
		// 4. 학과 목록에서 조건에 맞는 학과 찾기
		return list.stream()
				// 5. 학교를 선택했다면 해당 학교의 학과만 남김
	            // 학교를 선택하지 않았다면 모든 학교의 학과를 대상으로 검색
				.filter(u -> !hasUniv || u[1].equals(univ.trim()))
				// 6. 각 데이터에서 학과명만 가져오기
				.map(u -> u[2])
				// 7. 학과명에 검색어가 포함되어 있는지 확인
	            // 검색어가 비어 있다면 모든 학과가 통과
				.filter(name -> norm(name).contains(k))
				.distinct()
				.sorted()
				.limit(hasUniv ? 200 : 30) // 학교 골랐으면 그 학교 학과 전부, 아니면 30개까지
				.collect(Collectors.toList());
	}

}
