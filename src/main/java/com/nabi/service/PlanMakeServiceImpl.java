package com.nabi.service;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.repository.PlanMakeQueryRepository;
import com.nabi.util.PythonClient;

@Service
public class PlanMakeServiceImpl implements PlanMakeService {

	@Autowired
	private PlanMakeQueryRepository planMakeQueryRepository;
	
	@Autowired
	private PythonClient pythonClient;
	
	@Override
	public List<Map<String, Object>> getExamList(Long id) throws Exception {
		return planMakeQueryRepository.findExamSubjectScheduleList(id);
	}

	@Override
	public Map<String, Object> fill(Map<String, Object> data) throws Exception {
	    Map<String, Object> body = new HashMap<>();
	    body.put("planType", data.get("planType"));
	    body.put("subjects", List.of("KOR", "ENG", "MATH"));
	    body.put("fallbackSubject", data.get("fallbackSubject"));
	    body.put("text", data.get("text"));
	    
	    List<String> selected = (List<String>) data.get("selectedSubjects");


	    Map<String, Object> result = pythonClient.post("/fill", body);

	    List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
	    
	    List<Map<String, Object>> kept = new ArrayList<>();
	    Set<String> skipped = new LinkedHashSet<>();

	    for (Map<String, Object> row : rows) {
	        String subject = (String) row.get("subject");
	        if (selected.contains(subject)) kept.add(row);
	        else skipped.add(subject);
	    }

	    result.put("rows", kept);
	    result.put("skippedSubjects", new ArrayList<>(skipped));
	    return result;
	}

	@Override
	public Map<String, Object> toc(List<MultipartFile> photos, String subject, String bookTitle, String bookType)
			throws Exception {
	    // 1) 검사: photos가 비었으면 막기, 타입이 jpeg/png가 아니면 막기
		if (photos == null || photos.isEmpty()) {
		    throw new IllegalArgumentException("사진이 없어요");
		}
		if (photos.size() > 10) {
		    throw new IllegalArgumentException("사진은 한 번에 10장까지 올릴 수 있어요");
		}
		for (MultipartFile p : photos) {
		    String type = p.getContentType();
		    if (p.isEmpty()) {
		        throw new IllegalArgumentException("빈 파일이 있어요");
		    }
		    if (!"image/jpeg".equals(type) && !"image/png".equals(type)) {
		        throw new IllegalArgumentException("JPG나 PNG 사진만 올릴 수 있어요");
		    }
		}
	    // 2) 사진마다 base64로 바꿔서 리스트로 만들기
	    List<Map<String, String>> photoList = new ArrayList<>();
	    for (MultipartFile p : photos) {
	        Map<String, String> item = new HashMap<>();
	        item.put("photoBase64", Base64.getEncoder().encodeToString(p.getBytes()));
	        item.put("mediaType", p.getContentType());
	        photoList.add(item);
	    }

	    // 3) 파이썬에 보낼 본문
	    Map<String, Object> body = new HashMap<>();
	    body.put("bookTitle", bookTitle);
	    body.put("bookType", bookType);
	    body.put("subject", subject);
	    body.put("photos", photoList);

	    // 4) 호출하고 5) 결과를 그대로 반환 (fill 때와 같은 방식)
	    return pythonClient.post("/TocPhoto", body);
	}

	@Override
	public Map<String, Object> interpret(Map<String, Object> body) throws Exception {
		 final Set<String> subjectCodes = Set.of("KOR", "ENG", "MATH");
		    final int maxRows = 30;      // 한 과목 교재 줄 상한
		    final int maxWish = 2000;    // 바라는 점 글자 상한

		    Object raw = body.get("subjects");
		    if (!(raw instanceof List) || ((List<?>) raw).isEmpty()) {
		        throw new IllegalArgumentException("과목이 없습니다");
		    }

		    List<Map<String, Object>> subjects = new ArrayList<>();
		    Set<String> seen = new HashSet<>();
		    for (Object o : (List<?>) raw) {
		        Map<String, Object> s = (Map<String, Object>) o;
		        String code = String.valueOf(s.get("subject"));
		        if (!subjectCodes.contains(code) || !seen.add(code)) {
		            throw new IllegalArgumentException("과목 코드가 올바르지 않습니다: " + code);
		        }

		        List<Object> rows = s.get("rows") instanceof List ? (List<Object>) s.get("rows") : new ArrayList<>();
		        if (rows.size() > maxRows) {
		            throw new IllegalArgumentException("교재 줄이 너무 많습니다");
		        }
		        String wish = s.get("wish") == null ? "" : String.valueOf(s.get("wish"));
		        if (wish.length() > maxWish) {
		            throw new IllegalArgumentException("바라는 점이 너무 깁니다");
		        }

		        // 파이썬이 쓰는 키만 골라서 보낸다 (목차 toc 같은 건 여기서 걸러진다)
		        Map<String, Object> one = new HashMap<>();
		        one.put("subject", code);
		        one.put("examDate", s.get("examDate"));
		        one.put("rows", rows);
		        one.put("wish", wish);
		        subjects.add(one);
		    }

		    Map<String, Object> py = new HashMap<>();
		    py.put("planType", "NAESIN");
		    py.put("today", body.get("today"));
		    py.put("planStart", body.get("planStart"));
		    py.put("planEnd", body.get("planEnd"));
		    py.put("subjects", subjects);

		    // ↓ fill 에서 파이썬을 부르는 줄을 그대로 복사하고 경로만 "/interpret" 로 바꾼다.
		    //    (예: return pythonClient.post("/interpret", py);)
		    return pythonClient.post("/interpret", py);
	}

	@Override
	public Map<String, Object> ratio(Map<String, Object> body) throws Exception {
		List<Map<String, Object>> subjects = (List<Map<String, Object>>) body.get("subjects");
	    int n = (subjects == null) ? 0 : subjects.size();
	    if (n < 2 || n > 3) throw new IllegalArgumentException("과목은 2~3개만 가능해요");

	    int min = (n == 3) ? 15 : 20;
	    int max = (n == 3) ? 50 : 60;

	    Map<String, Object> payload = new HashMap<>(body);   // 프런트 값 복사 후 서버 값 덮어쓰기
	    payload.put("minPct", min);
	    payload.put("maxPct", max);
	    payload.put("pinned", List.of());
	    payload.put("wishes", List.of());
	    payload.put("weeklyMinutes", null);

        try {
            Map<String, Object> res = pythonClient.post("/ratio", payload);   // ← interpret의 호출부 참고
            validateRatio(res, subjects, min, max);
            return res;
        } catch (Exception e) {
        	e.printStackTrace();
        	throw new IllegalStateException("비율 제안 실패", e);
        }
	    
	}
	
	private void validateRatio(Map<String, Object> res, List<Map<String, Object>> subjects, int min, int max) {
	    List<Map<String, Object>> ratios = (List<Map<String, Object>>) res.get("ratios");
	    if (ratios == null || ratios.size() != subjects.size()) throw new IllegalStateException("ratios 개수 불일치");

	    Set<String> expected = subjects.stream().map(s -> (String) s.get("subject")).collect(Collectors.toSet());
	    Set<String> actual = ratios.stream().map(r -> (String) r.get("subject")).collect(Collectors.toSet());
	    if (!expected.equals(actual)) throw new IllegalStateException("과목 불일치");

	    int sum = 0;
	    for (Map<String, Object> r : ratios) {
	        int pct = ((Number) r.get("pct")).intValue();    // JSON 숫자는 Integer/Double로 올 수 있어 Number로 받음
	        if (pct % 5 != 0 || pct < min || pct > max) throw new IllegalStateException("pct 위반: " + pct);
	        String why = (String) r.get("why");
	        if (why != null && why.length() > 50) throw new IllegalStateException("why 길이 초과");
	        sum += pct;
	    }
	    if (sum != 100) throw new IllegalStateException("합계 " + sum);
	}

}
