package com.nabi.controller.mypage;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.ExamScheduleDto;
import com.nabi.dto.ExamScheduleSubjectDto;
import com.nabi.dto.SubjectDto;
import com.nabi.dto.mypage.ExamScheduleListDto;
import com.nabi.service.mypage.ExamScheduleService;

@RestController
public class ExamScheduleController {
	
	@Autowired
	private ExamScheduleService examScheduleService;
	
	@PostMapping("/mypage/exam/schedule/write")
	public ResponseEntity<Long> examScheduleReg(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody ExamScheduleDto examScheduleDto) {
		try {
			examScheduleDto.setMemberId(principal.getMember().getMemberId());
			examScheduleDto.setSchoolId(principal.getMember().getSchool().getSchoolId());
			examScheduleDto.setGrade(principal.getMember().getGrade());
			Long scheduleId = examScheduleService.regExamSchedule(examScheduleDto);
			return ResponseEntity.ok(scheduleId);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	@PostMapping("/mypage/exam/{scheduleId}/subject/write")
	public ResponseEntity<Long> examScheduleSubjectReg(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody ExamScheduleSubjectDto examScheduleSubjectDto,
			@PathVariable("scheduleId") Long scheduleId) {
		
		try {
			examScheduleSubjectDto.setScheduleId(scheduleId);
			examScheduleSubjectDto.setSchoolId(principal.getMember().getSchool().getSchoolId());
			examScheduleSubjectDto.setGrade(principal.getMember().getGrade());
			examScheduleSubjectDto.setMemberId(principal.getMember().getMemberId());
			Long examSubjectId = examScheduleService.regExamScheduleSubject(examScheduleSubjectDto);
			return ResponseEntity.ok(examSubjectId);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 시험 일정 수정
	@PostMapping("/mypage/exam/modify/{scheduleId}")
	public ResponseEntity<Boolean> examScheduleModify(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("scheduleId") Long ScheduleId,
			@RequestBody ExamScheduleDto examScheduleDto) {
		
		try {
			Long memberId = principal.getMember().getMemberId();
			examScheduleService.modifyExamSchedule(ScheduleId, memberId, examScheduleDto);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 시험 과목 일정 수정
	@PostMapping("/mypage/exam/subject/modify/{examSubjectId}")
	public ResponseEntity<Boolean> examScheduleSubjectModify(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("examSubjectId") Long examSubjectId,
			@RequestBody ExamScheduleSubjectDto examScheduleSubjectDto) {
		
		try {
			Long memberId = principal.getMember().getMemberId();
			examScheduleService.modiftExamScheduleSubject(examSubjectId, memberId, examScheduleSubjectDto);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	
	// 시험 일정 삭제
	@PostMapping("/mypage/exam/delete/{scheduleId}")
	public ResponseEntity<Boolean> examScheduleDelete(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("scheduleId") Long scheduleId) {
		
		try {
			Long memberId = principal.getMember().getMemberId();
			examScheduleService.deleteExamSchedule(scheduleId, memberId);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 시험 과목 일정 삭제
	@PostMapping("/mypage/exam/subject/delete/{examSubjectId}")
	public ResponseEntity<Boolean> examScheduleSubjectDelete(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("examSubjectId") Long examSubjectId) {
		
		try {
			Long memberId = principal.getMember().getMemberId();
			examScheduleService.deleteExamScheduleSubject(examSubjectId, memberId);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 과목 목록 가져오기
	@GetMapping("/mypage/subjects")
	public ResponseEntity<List<SubjectDto>> subjectList() {
		try {
			return ResponseEntity.ok(examScheduleService.subjectList());
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 내 시험+과목 일정 가져오기
	@GetMapping("/mypage/exam/schedule/list")
	public ResponseEntity<List<ExamScheduleListDto>> examScheduleList(
			@AuthenticationPrincipal PrincipalDetails principal) {
		
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(examScheduleService.examScheduleList(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build(); 
		}
	}
}
