package com.nabi.service.mypage;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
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
import com.nabi.entity.SchoolScore;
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
		// TODO Auto-generated method stub
		return null;
	}

}