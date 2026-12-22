package com.nabi.service.mypage;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import javax.annotation.PostConstruct;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.dto.GoalDto;
import com.nabi.entity.Goal;
import com.nabi.repository.GoalRepository;

@Service
@Transactional
public class GoalServiceImpl implements GoalService {

	@Autowired
	private GoalRepository goalRepository;
	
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
	
	// 정렬 기준 - 검색어로 시작하는 이름 먼저, 가나다순
	private Comparator<String> order(String k) {
		// false(시작함)가 앞
		return Comparator.comparing((String name) -> !norm(name).startsWith(k))
				.thenComparing(name -> name);
	}
	
	
	// 학교 검색
	@Override
	public List<String> searchUniv(String keyword, String major) throws Exception {
		// 1. 검색어 정리 → 사용자가 입력한 검색어의 공백 등을 정리하는 함수
		String k = norm(keyword);
		boolean hasMajor = major != null && !major.trim().isEmpty();
		// 2. 검색어 비어있으면 검색 안함 - 모든 학교 나올 수 있어서
		if(k.isEmpty() && !hasMajor) return new ArrayList<>();
		
		// 3. 학교 목록에서 검색어와 일치하는 학교 찾기
		return list.stream()
					.filter(u -> !hasMajor || u[2].equals(major.trim()))
					// 4. 각 데이터에서 학교명만 가져오기
					.map(u -> u[1])
					// 5. 학교명에 검색어가 포함되어 있는지 확인하고 그것만 남김
					.filter(name -> norm(name).contains(k))
					// 6. 중복 학교 제거
					.distinct()
					// 7. 학교명 가나다 정렬
					.sorted(order(k))
					.limit(hasMajor ? 200 : 30)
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
				// ① 학교 골랐으면 그 학교만 남김
				.filter(u -> !hasUniv || u[1].equals(univ.trim()))
				// 6. 각 데이터에서 학과명만 가져오기
				.map(u -> u[2])
				// 7. 학과명에 검색어가 포함되어 있는지 확인
	            // 검색어가 비어 있다면 모든 학과가 통과
				// ② 남은 것 중 검색어 들어간 것만
				.filter(name -> norm(name).contains(k))
				.distinct()
				.sorted(order(k))
				.limit(hasUniv ? 200 : 30) // 학교 골랐으면 그 학교 학과 전부, 아니면 30개까지
				.collect(Collectors.toList());
	}

	// 목표 불러오기
	@Override
	public GoalDto getGoal(Long memberId) throws Exception {
		return goalRepository.findById(memberId)
				.map(g -> g.toDto())
				.orElse(null); // 아직 저장한 적 없으면 null
	}

	@Override
	public void saveGoal(Long memberId, GoalDto goalDto) throws Exception {
		// 빈 값이면 빈 배열로 저장 (JSON칸이라 null 대신 [])
		String tracks = goalDto.getTracks() == null ? "[]" : goalDto.getTracks();
		String fields = goalDto.getFields() == null ? "[]" : goalDto.getFields();
		String univ = goalDto.getUniv() == null ? "[]" : goalDto.getUniv();
		
		// ① DB에서 꺼냄
		Goal goal = goalRepository.findById(memberId).orElse(null);
		if(goal == null) {
			// 처음 저장 → 새로 만들기
			goalDto.setMemberId(memberId);
			goalDto.setFields(fields);
			goalDto.setTracks(tracks);
			goalDto.setUniv(univ);
			goalRepository.save(goalDto.toEntity());
		} else {
			// 이미 있음 → 값만 바꾸면 끝나면서 자동 저장
			// ② 값만 바꿈
			// save 안 부름 → 메서드 끝 → 트랙잭션 끝 → JPA가 UPDATE 자동 실행
			goal.setTracks(tracks);
			goal.setFields(fields);
			goal.setUniv(univ);
		}
	}
	
	// [목표 별] 추가: 학교 · 학과 하나만 목표에 넣거나 뺌
	//   목표 저장(saveGoal)은 칩 + 학교 목록을 통째로 덮어써서, 상담 화면에서 쓰면 칩이 날아갈 수 있음 → 따로 만듦
	//   같은 학교인지는 띄어쓰기만 빼고 비교 (로드맵의 "내 목표" 표시와 같은 방법)
	@Override
	public boolean toggleUniv(Long memberId, String univ, String major) throws Exception {
		if(univ == null || univ.trim().isEmpty()) throw new Exception("학교 이름이 없어요");
		com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
		
		// ① 지금 목표 학교 목록 꺼내기 (목표가 아예 없으면 빈 목록)
		Goal goal = goalRepository.findById(memberId).orElse(null);
		List<java.util.Map<String, String>> list = new ArrayList<>();
		if(goal != null && goal.getUniv() != null)
			list = om.readValue(goal.getUniv(),
					new com.fasterxml.jackson.core.type.TypeReference<List<java.util.Map<String, String>>>() {});
		
		// ② 있으면 빼고, 없으면 넣기
		boolean removed = list.removeIf(g -> sameName(g.get("univ"), univ) && sameName(g.get("major"), major));
		if(!removed) {
			java.util.Map<String, String> one = new java.util.LinkedHashMap<>();
			one.put("univ", univ);
			one.put("major", major);
			list.add(one);
		}
		String json = om.writeValueAsString(list);
		
		// ③ 저장 - 목표가 처음이면 칩은 빈 배열로 새로 만들고, 있으면 학교 목록만 바꿈
		if(goal == null) {
			goalRepository.save(GoalDto.builder()
					.memberId(memberId).tracks("[]").fields("[]").univ(json)
					.build().toEntity());
		} else {
			goal.setUniv(json); // 트랜잭션 끝나면 JPA가 UPDATE
		}
		return !removed; // true = 이제 목표임
	}
	
	// [목표 별] 띄어쓰기만 빼고 같은 이름인지 (둘 다 비었으면 같음 - 학과 없이 학교만 담은 경우)
	private boolean sameName(String a, String b) {
		String x = a == null ? "" : a.replace(" ", "");
		String y = b == null ? "" : b.replace(" ", "");
		return x.equals(y);
	}

}
