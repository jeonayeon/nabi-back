package com.nabi.service.mypage;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import javax.transaction.Transactional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.nabi.dto.MockScoreAreaDto;
import com.nabi.dto.MockScoreDto;
import com.nabi.dto.SchoolScoreDto;
import com.nabi.dto.SchoolScoreSubjectDto;
import com.nabi.entity.MockScore;
import com.nabi.entity.MockScoreArea;
import com.nabi.entity.SchoolScore;
import com.nabi.entity.SchoolScoreSubject;
import com.nabi.repository.MockScoreAreaRepository;
import com.nabi.repository.MockScoreRepository;
import com.nabi.repository.SchoolScoreRepository;
import com.nabi.repository.SchoolScoreSubjectRepository;

@Service
@Transactional
public class ScoreServiceImpl implements ScoreService {

	@Autowired
	private SchoolScoreRepository schoolScoreRepository;
	@Autowired
	private SchoolScoreSubjectRepository schoolScoreSubjectRepository;
	@Autowired
	private MockScoreAreaRepository mockScoreAreaRepository;
	@Autowired
	private MockScoreRepository mockScoreRepository;
	
	// 내신 성적 등록
	// 학기 + 과목 저장 중 하나라도 실패하면 전부 취소
	@Override
	public Long regNaesin(Long memberId, List<SchoolScoreSubjectDto> subjects) throws Exception {
		if(subjects == null || subjects.isEmpty()) throw new Exception("과목 없음");
		
		// 1. 학년 학기는 첫 과목 기준
		Integer schoolGrade = subjects.get(0).getSchoolGrade();
		Integer semester = subjects.get(0).getSemester();
		
		// 2. 같은 학년 학기 중복 등록 막기
		if(schoolScoreRepository.existsByMember_MemberIdAndSchoolGradeAndSemester(
				memberId, schoolGrade, semester)) {
			throw new Exception("이미 등록된 학기");
		}

		// 3. 학기 평균 등급 계산(학점 가중 평균, 석차등급 있는 과목만)
		BigDecimal sum = BigDecimal.ZERO;
		int creditsum = 0;
		for(SchoolScoreSubjectDto s: subjects) {
			if(s.getRankGrade() != null && s.getCredit() != null) {
				sum = sum.add(BigDecimal.valueOf((long) s.getRankGrade() * s.getCredit()));
				creditsum += s.getCredit();
			}
		}
		BigDecimal avgGrade = creditsum == 0 ? null
				: sum.divide(BigDecimal.valueOf(creditsum), 2, RoundingMode.HALF_UP);
		
		// 4. 학기 성적 저장
		SchoolScoreDto scoreDto = SchoolScoreDto.builder()
					.memberId(memberId)
					.schoolGrade(schoolGrade)
					.avgGrade(avgGrade)
					.semester(semester)
					.build();
		SchoolScore score = scoreDto.toEntity(); // dto db에 저장하기 위해 entity로 변환
		schoolScoreRepository.save(score);
		
		//5. 과목별 성적 저장
		for(SchoolScoreSubjectDto s : subjects) {
			s.setScoreId(score.getScoreId()); // 어느 학기 성적의 과목인지 연결
			s.setMemberId(memberId);
			s.setSchoolGrade(schoolGrade);
			s.setSemester(semester);
			schoolScoreSubjectRepository.save(s.toEntity());
		}
		return score.getScoreId();
	}

	// 모고, 수능 성적 등록
	@Override
	public Long regMock(Long memberId, List<MockScoreAreaDto> areas) throws Exception {
		if(areas == null || areas.isEmpty()) throw new Exception("영역 없음");
		
		// 1. 시험 정보 
		String examName = areas.get(0).getExamName();
		LocalDate examDate = areas.get(0).getExamDate();
		String org = areas.get(0).getOrg();
		Integer schoolGrade = areas.get(0).getSchoolGrade();
		String examKind = areas.get(0).getExamKind();
		
		// 2. 같은 시험 중복 막기
		if(mockScoreRepository.existsByMember_MemberIdAndExamNameAndExamDate(memberId, examName, examDate)) {
			throw new Exception("이미 등록된 시험");
		}
		
		// 3. 평균 등급 (한국사·제2외국어 제외, 등급 있는 영역만)
		int sum = 0;
		int cnt = 0;
		for(MockScoreAreaDto a : areas) {
			if(a.getGrade() == null) continue;
			if("한국사".equals(a.getArea()) || "제2외국어".equals(a.getArea())) continue;
			sum += a.getGrade();
			cnt++;
		}
		BigDecimal avgGrade = cnt == 0 ? null 
				: BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(cnt), 2, RoundingMode.HALF_UP);
		
		// 4. 시험 저장
		MockScoreDto mockDto = MockScoreDto.builder()
				.memberId(memberId)
				.examName(examName)
				.examDate(examDate)
				.examOrg(org)
				.avgGrade(avgGrade)
				.schoolGrade(schoolGrade)
				.examKind((examKind) == null ? "MOCK" : examKind) // 안 보내면 모의고사
				.build();
		MockScore mock = mockDto.toEntity();
		mockScoreRepository.save(mock);
		
		// 5. 영역별 성적 저장
		for(MockScoreAreaDto a : areas) {
			a.setMockId(mock.getMockId()); // 어느 시험 영역인지 연결
			a.setMemberId(memberId);
			a.setExamName(examName);
			a.setExamDate(examDate);
			a.setOrg(org);
			mockScoreAreaRepository.save(a.toEntity());
		}
		return mock.getMockId();
	}

	// 내신 시험 목록 - 학년·학기 순, 최신순 → 부모만 꺼내고 과목 점수X, toDto 한번으로 끝
	@Override
	public List<SchoolScoreDto> getNaesinList(Long memberId) throws Exception {
		return schoolScoreRepository.findByMember_MemberIdOrderBySchoolGradeDescSemesterDesc(memberId)
				.stream()
				.map(s -> s.toDto())
				.collect(Collectors.toList());
	}

	// 정시 시험 목록 - 최신순
	@Override
	public List<MockScoreDto> getMockList(Long memberId) throws Exception {
		return mockScoreRepository.findByMember_MemberIdOrderByExamDateDesc(memberId)
				.stream()
				.map(m -> m.toDto())
				.collect(Collectors.toList());
	}

	// 내신 전체 평균 - 성적 없으면 null
	@Override
	public Double naesinTotalAvg(Long memberId) throws Exception {
		return schoolScoreSubjectRepository.naesinTotalAvg(memberId);
	}

	// 내신 + 정시 상세 보기
	@Override
	public List<SchoolScoreSubjectDto> getNaesinDetail(Long memberId, Long scoreId) throws Exception {
		// 성적 있는지 + 본인 성적인지
		SchoolScore score = schoolScoreRepository.findById(scoreId)
				.orElseThrow(() -> new Exception("내신 성적 없음"));
		if(!score.getMember().getMemberId().equals(memberId)) throw new Exception("본인 성적 아님");
		
		// 딸린 과목들 성적 → dto로
		return schoolScoreSubjectRepository.findBySchoolScore_ScoreId(scoreId)
				.stream()
				.map(s -> s.toDto())
				.collect(Collectors.toList());
	}

	@Override
	public List<MockScoreAreaDto> getMockDetail(Long memberId, Long mockId) throws Exception {
		// 성적 유무 + 본인 것인지
		MockScore mock = mockScoreRepository.findById(mockId)
				.orElseThrow(() -> new Exception("정시 성적 없음"));
		if(!mock.getMember().getMemberId().equals(memberId)) throw new Exception("본인 성적 아님");
		
		// 딸린 과목 성적
		return mockScoreAreaRepository.findByMock_MockId(mockId)
				.stream()
				.map(m -> {
					MockScoreAreaDto dto = m.toDto();
					// 학년 시험 종류는 영역 테이블에 X, 부모에만 있음 → 채워서 보냄
					dto.setSchoolGrade(mock.getSchoolGrade());
					dto.setExamKind(mock.getExamKind());
					return dto;
				})
				.collect(Collectors.toList());
	}

	// 내신 학년, 학기 수정
	@Override
	public void modifyNaesin(Long scoreId, Long memberId, SchoolScoreDto schoolScoreDto) throws Exception {
		SchoolScore schoolScore = schoolScoreRepository.findByScoreIdAndMember_MemberId(scoreId, memberId)
				.orElseThrow(()->new Exception("내신 오류"));
		
		// 수정했는데 중복이면 막기
		boolean changed = !schoolScoreDto.getSchoolGrade().equals(schoolScore.getSchoolGrade())
				|| !schoolScoreDto.getSemester().equals(schoolScore.getSemester());
		if(changed && schoolScoreRepository.existsByMember_MemberIdAndSchoolGradeAndSemester(memberId, schoolScoreDto.getSchoolGrade(), schoolScoreDto.getSemester())) {
			throw new Exception("이미 등록된 학년 및 학기");
		}
		
		// 내신 학년 학기 수정
		schoolScore.setSchoolGrade(schoolScoreDto.getSchoolGrade());
		schoolScore.setSemester(schoolScoreDto.getSemester());
		
		// 연결된 과목들의 학년, 학기도 같이 변경
		for(SchoolScoreSubject subject : schoolScoreSubjectRepository.findBySchoolScore_ScoreId(scoreId)) {
			subject.setSchoolGrade(schoolScoreDto.getSchoolGrade());
			subject.setSemester(schoolScoreDto.getSemester());
		}
	}
	
	// 내신 학기 삭제 - 과목 먼저 지우고 학기 삭제
	@Override
	public void deleteNaesin(Long scoreId, Long memberId) throws Exception {
		SchoolScore schoolScore = schoolScoreRepository.findByScoreIdAndMember_MemberId(scoreId, memberId)
				.orElseThrow(()->new Exception("내신 오류"));
		schoolScoreSubjectRepository.deleteBySchoolScore_ScoreId(scoreId);
		schoolScoreRepository.delete(schoolScore);
	}
	// 내신 수정 추가(dto에 scoreId 담아서 옴)
	@Override
	public Long regNaesinSubject(Long memberId, SchoolScoreSubjectDto subjectDto) throws Exception {
		SchoolScore schoolScore = schoolScoreRepository.findByScoreIdAndMember_MemberId(subjectDto.getScoreId(), memberId)
				.orElseThrow(()->new Exception("내신 오류"));
		
		// 학년 학기는 부모에서 가져옴
		subjectDto.setMemberId(memberId);
		subjectDto.setSchoolGrade(schoolScore.getSchoolGrade());
		subjectDto.setSemester(schoolScore.getSemester());
		
		SchoolScoreSubject subject = subjectDto.toEntity();
		schoolScoreSubjectRepository.save(subject);
		recalcNaesin(schoolScore); // 평균계산다시
		return subject.getSubjectScoreId();
	}
	
	// 내신 과목 성적 수정
	@Override
	public void modifyNaesinSubject(Long subjectScoreId, Long memberId, SchoolScoreSubjectDto subjectDto)
			throws Exception {
		SchoolScoreSubject subject = schoolScoreSubjectRepository.findBySubjectScoreIdAndMember_MemberId(subjectScoreId, memberId)
				.orElseThrow(() -> new Exception("과목 성적 오류"));
		
		subject.setSubject(subjectDto.getSubject());
		subject.setSubjectType(subjectDto.getSubjectType());
		subject.setCredit(subjectDto.getCredit());
		subject.setRankGrade(subjectDto.getRankGrade());
		subject.setAchievement(subjectDto.getAchievement());
		subject.setRawScore(subjectDto.getRawScore());
		subject.setStudentCnt(subjectDto.getStudentCnt());
		subject.setSubjectAvg(subjectDto.getSubjectAvg());
		
		recalcNaesin(subject.getSchoolScore());
	}
	
	// 내신 과목 삭제
	@Override
	public void delteNaesinSubject(Long subjectScoreId, Long memberId) throws Exception {
		SchoolScoreSubject subject = schoolScoreSubjectRepository.findBySubjectScoreIdAndMember_MemberId(subjectScoreId, memberId)
				.orElseThrow(() -> new Exception("과목 성적 오류"));
		
		SchoolScore schoolScore = subject.getSchoolScore();
		schoolScoreSubjectRepository.delete(subject);
		recalcNaesin(schoolScore);
	}
	
	// 학기 평균 다시 계산
	private void recalcNaesin(SchoolScore schoolScore) {
		BigDecimal sum = BigDecimal.ZERO;
		BigDecimal creditSum = BigDecimal.ZERO;
		for(SchoolScoreSubject s : schoolScoreSubjectRepository.findBySchoolScore_ScoreId(schoolScore.getScoreId())) {
			if(s.getRankGrade() == null || s.getCredit() == null) continue;
			sum = sum.add(BigDecimal.valueOf(s.getRankGrade()).multiply(BigDecimal.valueOf(s.getCredit())));
			creditSum = creditSum.add(BigDecimal.valueOf(s.getCredit()));
		}
		schoolScore.setAvgGrade(creditSum.signum() == 0 ? null : sum.divide(creditSum, 2, RoundingMode.HALF_UP));
	}

	// 정시 시험 수정 - 이름, 날짜, 기관, 학년, 종류
	@Override
	public void modifyMock(Long mockeId, Long memberId, MockScoreDto mockScoreDto) throws Exception {
		MockScore mockScore = mockScoreRepository.findByMockIdAndMember_MemberId(mockeId, memberId)
				.orElseThrow(()->new Exception("모고 성적 오류"));
		
		// 중복 막기
		boolean changed = !mockScoreDto.getExamName().equals(mockScore.getExamName()) ||
				!mockScoreDto.getExamDate().equals(mockScore.getExamDate());
		if(changed && mockScoreRepository.existsByMember_MemberIdAndExamNameAndExamDate(memberId, mockScoreDto.getExamName(), mockScoreDto.getExamDate())) {
			throw new Exception("이미 등록된 정보");
		}
		
		mockScore.setExamName(mockScoreDto.getExamName());
		mockScore.setExamDate(mockScoreDto.getExamDate());
		mockScore.setExamOrg(mockScoreDto.getExamOrg());
		mockScore.setExamKind(mockScoreDto.getExamKind());
		mockScore.setSchoolGrade(mockScoreDto.getSchoolGrade());
		
		// 연결된 영역도 같이 수정
		for(MockScoreArea area : mockScoreAreaRepository.findByMock_MockId(mockeId)) {
			area.setExamName(mockScoreDto.getExamName());
			area.setExamDate(mockScoreDto.getExamDate());
			area.setOrg(mockScoreDto.getExamOrg());
		}
	}

	// 정시 시험 삭제 - 영역 먼저
	@Override
	public void deleteMock(Long mockId, Long memberId) throws Exception {
		MockScore mockScore = mockScoreRepository.findByMockIdAndMember_MemberId(mockId, memberId)
				.orElseThrow(()->new Exception("모고 성적 오류"));
		mockScoreAreaRepository.deleteByMock_MockId(mockId);
		mockScoreRepository.delete(mockScore);
	}
	
	// 정시 수정 추가
	@Override
	public Long regMockSubject(Long memberId, MockScoreAreaDto areaDto) throws Exception {
		MockScore mockScore = mockScoreRepository.findByMockIdAndMember_MemberId(areaDto.getMockId(), memberId)
				.orElseThrow(()->new Exception("모고 성적 오류"));
		
		areaDto.setMemberId(memberId);
		areaDto.setExamName(mockScore.getExamName());
		areaDto.setExamDate(mockScore.getExamDate());
		areaDto.setExamKind(mockScore.getExamKind());
		areaDto.setOrg(mockScore.getExamOrg());

		MockScoreArea area = areaDto.toEntity();
		mockScoreAreaRepository.save(area);
		recalcMock(mockScore);
		return area.getAreaScoreId();
	}	
	
	// 정시 영역 성적 수정
	@Override
	public void modifyMockSubject(Long areaScoreId, Long memberId, MockScoreAreaDto areaDto) throws Exception {
		MockScoreArea area = mockScoreAreaRepository.findByAreaScoreIdAndMember_MemberId(areaScoreId, memberId)
				.orElseThrow(()-> new Exception("영역 성적 오류"));
		
		area.setArea(areaDto.getArea());
		area.setElective(areaDto.getElective());
		area.setRawScore(areaDto.getRawScore());
		area.setPercentile(areaDto.getPercentile());
		area.setStdScore(areaDto.getStdScore());
		area.setGrade(areaDto.getGrade());

		recalcMock(area.getMock());
	}
	
	// 정시 영역 삭제
	@Override
	public void delteMockSubject(Long areaScoreId, Long memberId) throws Exception {
		MockScoreArea area = mockScoreAreaRepository.findByAreaScoreIdAndMember_MemberId(areaScoreId, memberId)
				.orElseThrow(()-> new Exception("영역 성적 오류"));
		
		MockScore mockScore = area.getMock();
		mockScoreAreaRepository.delete(area);
		recalcMock(mockScore);
	}

	// 시험 평균 다시 계산 - 한국사·제2외국어 제외, 등급 단순 평균
	private void recalcMock(MockScore mock) {
		BigDecimal sum = BigDecimal.ZERO;
		int cnt = 0;
		for (MockScoreArea a : mockScoreAreaRepository.findByMock_MockId(mock.getMockId())) {
			if (a.getGrade() == null || "한국사".equals(a.getArea()) || "제2외국어".equals(a.getArea())) continue;
			sum = sum.add(BigDecimal.valueOf(a.getGrade()));
			cnt++;
		}
		mock.setAvgGrade(cnt == 0 ? null : sum.divide(BigDecimal.valueOf(cnt), 2, RoundingMode.HALF_UP));
	}

	
	
	
	

}