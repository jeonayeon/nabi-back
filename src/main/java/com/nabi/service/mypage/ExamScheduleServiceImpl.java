package com.nabi.service.mypage;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.dto.ExamScheduleDto;
import com.nabi.dto.ExamScheduleSubjectDto;
import com.nabi.dto.SubjectDto;
import com.nabi.dto.mypage.ExamScheduleListDto;
import com.nabi.entity.ExamSchedule;
import com.nabi.entity.ExamScheduleSubject;
import com.nabi.entity.Subject;
import com.nabi.repository.ExamScheduleRepository;
import com.nabi.repository.ExamScheduleSubjectRepository;
import com.nabi.repository.SubjectRepository;

@Service
@Transactional
public class ExamScheduleServiceImpl implements ExamScheduleService {

	@Autowired
	private ExamScheduleRepository examScheduleRepository;
	@Autowired
	private ExamScheduleSubjectRepository examScheduleSubjectRepository;
	@Autowired
	private SubjectRepository subjectRepository;
	
	// 시험 일정 등록
	@Override
	public Long regExamSchedule(ExamScheduleDto examScheduleDto) throws Exception {
		ExamSchedule examSchedule = examScheduleDto.toEntity();
		examScheduleRepository.save(examSchedule);
		return examSchedule.getScheduleId();
	}

	// 각 시험 과목 일정 등록
	@Override
	public Long regExamScheduleSubject(ExamScheduleSubjectDto examScheduleSubjectDto) throws Exception {
		ExamSchedule examSchedule = examScheduleRepository.findById(examScheduleSubjectDto.getScheduleId())
				.orElseThrow(()-> new Exception("시험 일정 오류"));
		Subject subject = subjectRepository.findById(examScheduleSubjectDto.getSubjectCode())
				.orElseThrow(()-> new Exception("과목 오류"));
		
		examScheduleSubjectDto.setExamName(examSchedule.getExamName());
		examScheduleSubjectDto.setExamType(examSchedule.getExamType());
		examScheduleSubjectDto.setSubjectName(subject.getName());
		
		ExamScheduleSubject examScheduleSubject = examScheduleSubjectDto.toEntity();
		examScheduleSubjectRepository.save(examScheduleSubject);
		return examScheduleSubject.getExamSubjectId();
	}

	// 시험 일정 수정
	@Override
	public void modifyExamSchedule(Long scheduleId, Long memberId, ExamScheduleDto examScheduleDto) throws Exception {
		ExamSchedule examSchedule = examScheduleRepository.findByScheduleIdAndMember_MemberId(scheduleId, memberId)
				.orElseThrow(()-> new Exception("시험 일정 오류"));
		
		// 시험 일정 수정
		examSchedule.setExamName(examScheduleDto.getExamName());
		examSchedule.setExamType(examScheduleDto.getExamType());
		examSchedule.setStartDate(examScheduleDto.getStartDate());
		examSchedule.setEndDate(examScheduleDto.getEndDate());
		
		// 연결된 과목 일정 수정
		// 여러개 일 수 있음 → 하나씩 꺼내서 변경
		// 목록에서 과목 일정 하나 꺼내서 담기 : 해당 시험 일정에 연결된 전체 과목 목록을 가져옴
		for(ExamScheduleSubject subject : examSchedule.getSubjects()) {
			subject.setExamName(examScheduleDto.getExamName());
			subject.setExamType(examScheduleDto.getExamType());
		}
	}

	// 시험 일정 삭제
	@Override
	public void deleteExamSchedule(Long scheduleId, Long memberId) throws Exception {
		ExamSchedule examSchedule = examScheduleRepository.findByScheduleIdAndMember_MemberId(scheduleId, memberId)
				.orElseThrow(()-> new Exception("시험 일정 오류"));
		
		examScheduleRepository.delete(examSchedule);
	}

	// 시험 과목 일정 수정
	@Override
	public void modifyExamScheduleSubject(Long examSubjectId, Long memberId,
			ExamScheduleSubjectDto examScheduleSubjectDto) throws Exception {
		ExamScheduleSubject examScheduleSubject = examScheduleSubjectRepository.findByExamSubjectIdAndMember_MemberId(examSubjectId, memberId)
				.orElseThrow(()-> new Exception("시험 과목 일정 오류"));
		Subject subject = subjectRepository.findById(examScheduleSubjectDto.getSubjectCode())
				.orElseThrow(()-> new Exception("과목 오류"));
		
		examScheduleSubject.setExamDate(examScheduleSubjectDto.getExamDate());
		examScheduleSubject.setSubjectName(subject.getName());
		
	}

	// 시험 과목 일정 삭제
	@Override
	public void deleteExamScheduleSubject(Long examSubjectId, Long memberId) throws Exception {
		ExamScheduleSubject examScheduleSubject = examScheduleSubjectRepository.findByExamSubjectIdAndMember_MemberId(examSubjectId, memberId)
				.orElseThrow(()-> new Exception("시험 과목 일정 오류"));
		examScheduleSubjectRepository.delete(examScheduleSubject);
	}

	// 과목 목록 가져오기
	@Override
	public List<SubjectDto> subjectList() throws Exception {
		return subjectRepository.findAll()
								.stream()
								.map(s->s.toDto())
								.collect(Collectors.toList());
	}

	// 내 시험+과목 일정 가져오기
	// 시험 하나마다 과목 일정까지 꺼내서 subjects에 한번에 같이 담음 → toDto 대신 builder로 조립, 목록 전용 dto를 따로 씀
	// 화면에서 바로 과목 날짜를 보여주기 위함
	@Override
	public List<ExamScheduleListDto> examScheduleList(Long memberId) throws Exception {
		// 1) 내 시험 전부
		return examScheduleRepository.findByMember_MemberIdOrderByStartDateAsc(memberId)
				.stream()
				.map(e -> ExamScheduleListDto.builder()
						.scheduleId(e.getScheduleId())
						.examName(e.getExamName())
						.examType(e.getExamType())
						.startDate(e.getStartDate())
						.endDate(e.getEndDate())
						// 2) 이 시험의 과목 일정
						.subjects(examScheduleSubjectRepository
								.findBySchedule_ScheduleIdOrderByExamDateAsc(e.getScheduleId())
								.stream()
								.map(s -> ExamScheduleSubjectDto.builder()
										.examSubjectId(s.getExamSubjectId())
										.examDate(s.getExamDate())
										.subjectCode(s.getSubjectCode() == null ? null : s.getSubjectCode().getSubjectCode())
										.subjectName(s.getSubjectName())
										.build())
								.collect(Collectors.toList()))
						.build())
				.collect(Collectors.toList());
										
	}
	
}
