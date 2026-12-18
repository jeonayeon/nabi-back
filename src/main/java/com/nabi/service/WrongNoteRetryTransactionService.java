
package com.nabi.service;

import java.util.Objects;

import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.wrongnote.WrongNoteRetryRequestDto;
import com.nabi.dto.wrongnote.WrongNoteRetryResponseDto;

import com.nabi.entity.GradingResult;
import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.StudyAnswer;
import com.nabi.entity.WrongNote;
import com.nabi.entity.LevelTestAnswer;
import com.nabi.entity.LevelTestSession;

import com.nabi.repository.WrongNoteRepository;
import com.nabi.repository.CreditHistoryRepository;
import com.nabi.service.credit.CreditUsageService;

import lombok.RequiredArgsConstructor;
import lombok.Value;

@Service
@RequiredArgsConstructor
public class WrongNoteRetryTransactionService {

    private final WrongNoteRepository wrongNoteRepository;
    private final ObjectMapper objectMapper;
    
    // 크레딧 처리
    private final CreditUsageService creditUsageService;
    private final CreditHistoryRepository creditHistoryRepository;
    
    // 영속성 컨텍스트 관리 및 최신 DB 데이터 조회
    @PersistenceContext
    private EntityManager entityManager;

    private static final int MAX_RETRY_COUNT = 3;

    private static final int MAX_ANSWER_LENGTH = 5000;
    private static final int MAX_SOLUTION_LENGTH = 10000;

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_RESOLVED = "RESOLVED";

    // ========================================
    // 1. 재풀이 채점용 임시 데이터
    // ========================================
    @Value
    public static class RetryContext {

        Long memberId;
        Long wrongNoteId;

        Long submissionId;
        Long attemptId;
        Long questionId;

        String subjectCode;
        String questionType;

        String questionSnapshot;

        String correctAnswer;
        String explanation;

        String studentAnswer;
        String studentSolution;

        Integer expectedRetryCount;
    }

    // ========================================
    // 2. 재풀이 준비 및 사전 검증
    // ========================================
    @Transactional(readOnly = true)
    public RetryContext prepareRetry(
            Long memberId,
            Long wrongNoteId,
            WrongNoteRetryRequestDto request
    ) {

        // 2-1. 요청 데이터 검증
        validateRequest(
                memberId,
                wrongNoteId,
                request
        );

        // 2-2. 오답노트 조회 및 회원 소유권 확인
        WrongNote note = findOwnedNote(
                memberId,
                wrongNoteId
        );

        // 2-3. 문제풀이 출처 검증
        validateProblemWrongNote(note);

        // 2-4. 재풀이 가능 상태 확인
        validateRetryState(
                note,
                request.getExpectedRetryCount()
        );

        // 2-5. 기존 문제 스냅샷 조회
        JsonNode snapshot = parseSnapshot(
                note.getQuestionSnapshot()
        );

        String questionType =
                getText(snapshot, "questionType");

        // 2-6. 지원하는 문제 유형 확인
        if (!"MULTIPLE_CHOICE".equals(questionType)
                && !"SHORT_ANSWER".equals(questionType)
                && !"ESSAY".equals(questionType)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "재풀이를 지원하지 않는 문제 유형입니다."
            );
        }

        // 2-7. 문제 내용 확인
        String questionText =
                getText(snapshot, "questionText");

        if (questionText == null
                || questionText.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "재풀이에 필요한 문제 정보가 없습니다."
            );
        }

        // 2-8. 기존 정답 및 해설 확인
        if (note.getCorrectAnswer() == null
                || note.getCorrectAnswer().isBlank()
                || note.getExplanation() == null
                || note.getExplanation().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "재풀이 채점 기준이 존재하지 않습니다."
            );
        }

        // 2-9. 기존 채점 정보 조회
        GradingResult result = note.getGradingResult();

        // [플랜 학습 연계] 학습 오답노트는 채점 결과·제출이 없다
        ProblemSubmission submission =
                result == null ? null : result.getAttempt().getSubmission();

        // 2-10. 과목 코드 확인
        String subjectCode =
                note.getSubjectCode() == null
                        ? null
                        : note.getSubjectCode().getSubjectCode();

        if (subjectCode == null
                || subjectCode.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "오답노트의 과목 정보가 존재하지 않습니다."
            );
        }

        // 2-11. 학생 답안 정리
        String studentAnswer =
                request.getStudentAnswer().trim();

        String studentSolution =
                request.getStudentSolution() == null
                        || request.getStudentSolution().isBlank()
                        ? null
                        : request.getStudentSolution().trim();

        // 객관식은 별도의 풀이 과정 사용하지 않음
        if ("MULTIPLE_CHOICE".equals(questionType)) {
            studentSolution = null;
        }

        // 2-12. 채점용 임시 데이터 반환
        return new RetryContext(
                memberId,
                wrongNoteId,

                submission == null ? null : submission.getSubmissionId(),
                result == null ? null : result.getAttempt().getAttemptId(),
                result == null ? null : result.getQuestion().getQuestionId(),

                subjectCode,
                questionType,

                note.getQuestionSnapshot(),

                note.getCorrectAnswer(),
                note.getExplanation(),

                studentAnswer,
                studentSolution,

                request.getExpectedRetryCount()
        );
    }

    // ========================================
    // 3. 재풀이 채점 완료 및 DB 갱신
    // ========================================
	 // 기존 객관식 자체 채점용
	    @Transactional
	    public WrongNoteRetryResponseDto completeRetry(
	            RetryContext context,
	            boolean isCorrect,
	            String feedback
	    ) {
	
	        return completeRetry(
	                context,
	                isCorrect,
	                feedback,
	                null
	        );
	    }
	
	
	    // AI 재채점 크레딧 연동용
	    @Transactional
	    public WrongNoteRetryResponseDto completeRetry(
	            RetryContext context,
	            boolean isCorrect,
	            String feedback,
	            String creditRequestKey
    ) {

    	// 3-1. 동일 오답노트 쓰기 잠금
    	WrongNote note = wrongNoteRepository
    	        .findByIdAndMemberIdForUpdate(
    	                context.getWrongNoteId(),
    	                context.getMemberId()
    	        )
    	        .orElseThrow(() -> new ResponseStatusException(
    	                HttpStatus.NOT_FOUND,
    	                "오답노트가 존재하지 않습니다."
    	        ));

    	// 3-1-1. 쓰기 잠금을 유지하며 최신 DB 데이터 조회
    	// 영속성 컨텍스트에 남아 있는 이전 상태 참조 방지
    	entityManager.refresh(
    	        note,
    	        LockModeType.PESSIMISTIC_WRITE
    	);

    	// 3-2. 문제풀이 출처 재검증
    	validateProblemWrongNote(note);

    	// 3-3. 재풀이 횟수 및 상태 재검증
    	validateRetryState(
    	        note,
    	        context.getExpectedRetryCount()
    	);

        // 3-4. 채점 중 문제 정보 변경 여부 확인
        GradingResult result = note.getGradingResult();

        if (!Objects.equals(
                    note.getQuestionSnapshot(),
                    context.getQuestionSnapshot()
                )
                || !Objects.equals(
                    note.getCorrectAnswer(),
                    context.getCorrectAnswer()
                )
                || !Objects.equals(
                    note.getExplanation(),
                    context.getExplanation()
                )
                // [플랜 학습 연계] 학습 오답노트는 채점 결과가 없어 문항·시도 비교를 건너뛴다
                || (result != null && !Objects.equals(
                    result.getQuestion().getQuestionId(),
                    context.getQuestionId()
                ))
                || (result != null && !Objects.equals(
                    result.getAttempt().getAttemptId(),
                    context.getAttemptId()
                ))) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "채점 기준이 변경되었습니다. 다시 시도해 주세요."
            );
        }

        // 3-5. 재풀이 횟수 증가
        int retryCount = getRetryCount(note) + 1;

        note.setRetryCount(retryCount);

        // 3-6. 오답 해결 상태 변경
        if (isCorrect) {
            note.setStatus(STATUS_RESOLVED);
        } else {
            note.setStatus(STATUS_ACTIVE);
        }

        // 3-7. 변경 내용 DB 반영
        wrongNoteRepository.saveAndFlush(note);
        
        // AI 재채점 크레딧 차감 확정
        if (creditRequestKey != null) {

            creditUsageService.completeInTransaction(
                    context.getMemberId(),
                    creditRequestKey
            );
        }

        // 3-8. 남은 재풀이 횟수 계산
        int remainingRetryCount = Math.max(
                0,
                MAX_RETRY_COUNT - retryCount
        );

        // 3-9. 추가 재풀이 가능 여부
        boolean canRetry =
                STATUS_ACTIVE.equals(note.getStatus())
                && remainingRetryCount > 0;

        // 3-10. 결과 메시지 생성
        String message;

        if (isCorrect) {

            message = "정답입니다. 오답 문제를 해결했습니다.";

        } else if (remainingRetryCount == 0) {

            message = "오답입니다. 재풀이 가능 횟수를 모두 사용했습니다.";

        } else {

            message = "오답입니다. 다시 한번 문제를 풀어보세요.";
        }

        // 3-11. 최종 재풀이 결과 반환
        return WrongNoteRetryResponseDto.builder()
                .success(true)

                .wrongNoteId(note.getWrongNoteId())
                .questionType(context.getQuestionType())

                .isCorrect(isCorrect)

                .retryCount(retryCount)
                .maxRetryCount(MAX_RETRY_COUNT)
                .remainingRetryCount(remainingRetryCount)

                .status(note.getStatus())
                .resolved(
                        STATUS_RESOLVED.equals(note.getStatus())
                )
                .canRetry(canRetry)

                // 정답 및 해설 즉시 공개
                .answerVisible(true)
                .correctAnswer(note.getCorrectAnswer())
                .explanation(note.getExplanation())

                .feedback(feedback)
                .message(message)
                .build();
    }

    // ========================================
    // 4. 재풀이 요청 데이터 검증
    // ========================================
    private void validateRequest(
            Long memberId,
            Long wrongNoteId,
            WrongNoteRetryRequestDto request
    ) {

        if (memberId == null || memberId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증이 필요합니다."
            );
        }

        if (wrongNoteId == null || wrongNoteId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "오답노트 ID가 올바르지 않습니다."
            );
        }

        if (request == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "재풀이 요청 정보가 존재하지 않습니다."
            );
        }

        // 학생 답안 필수 입력
        if (request.getStudentAnswer() == null
                || request.getStudentAnswer().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "답안을 입력해 주세요."
            );
        }

        // 학생 답안 길이 제한
        if (request.getStudentAnswer().length()
                > MAX_ANSWER_LENGTH) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "답안은 5000자 이하로 입력해 주세요."
            );
        }

        // 학생 풀이 과정 길이 제한
        if (request.getStudentSolution() != null
                && request.getStudentSolution().length()
                    > MAX_SOLUTION_LENGTH) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "풀이 과정은 10000자 이하로 입력해 주세요."
            );
        }

        // 예상 재풀이 횟수 확인
        if (request.getExpectedRetryCount() == null
                || request.getExpectedRetryCount() < 0
                || request.getExpectedRetryCount()
                    > MAX_RETRY_COUNT) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "재풀이 횟수 정보가 올바르지 않습니다."
            );
        }
    }

    // ========================================
    // 5. 회원 소유 오답노트 조회
    // ========================================
    private WrongNote findOwnedNote(
            Long memberId,
            Long wrongNoteId
    ) {

        return wrongNoteRepository
                .findByWrongNoteIdAndMember_MemberId(
                        wrongNoteId,
                        memberId
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "오답노트가 존재하지 않습니다."
                ));
    }

    // ========================================
    // 6. 재풀이 가능 상태 검증
    // ========================================
    private void validateRetryState(
            WrongNote note,
            Integer expectedRetryCount
    ) {

        int retryCount = getRetryCount(note);

        // 동일 회차 중복 처리 방지
        if (!Objects.equals(
                retryCount,
                expectedRetryCount
        )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "재풀이 정보가 변경되었습니다. 다시 조회해 주세요."
            );
        }

        // 이미 해결된 문제 차단
        if (STATUS_RESOLVED.equals(note.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 해결된 오답 문제입니다."
            );
        }

        // 미해결 상태인지 확인
        if (!STATUS_ACTIVE.equals(note.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "재풀이할 수 없는 오답노트 상태입니다."
            );
        }

        // 최대 재풀이 횟수 제한
        if (retryCount >= MAX_RETRY_COUNT) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "재풀이 가능 횟수를 모두 사용했습니다."
            );
        }
    }

    // ========================================
    // 7. 문제풀이 출처 오답노트 검증
    // ========================================
    private void validateProblemWrongNote(
            WrongNote note
    ) {

        if (note == null
                || note.getMember() == null) {

            throw invalidWrongNote();
        }
        

	     // 레벨테스트 오답노트 출처 검증
	     if (note.getLevelTestAnswer() != null) {
	
	         LevelTestAnswer answer = note.getLevelTestAnswer();
	
	         if (answer.getSessionQuestion() == null
	                 || answer.getSessionQuestion().getSession() == null
	                 || answer.getQuestion() == null
	                 || answer.getSessionQuestion().getQuestion() == null
	                 || !Boolean.FALSE.equals(answer.getIsCorrect())) {
	
	             throw invalidWrongNote();
	         }
	
	         LevelTestSession session =
	                 answer.getSessionQuestion().getSession();
	
	         // 회원 소유권 검증
	         if (session.getMember() == null
	                 || !Objects.equals(
	                         session.getMember().getMemberId(),
	                         note.getMember().getMemberId()
	                 )) {
	
	             throw invalidWrongNote();
	         }
	
	         // 실제 출제 문항과 답안의 문제 일치 확인
	         if (!Objects.equals(
	                 answer.getQuestion().getQuestionId(),
	                 answer.getSessionQuestion()
	                         .getQuestion().getQuestionId()
	         )) {
	
	             throw invalidWrongNote();
	         }
	
	         // 제출이 완료된 레벨테스트만 재풀이 허용
	         String sessionStatus = session.getStatus();
	
	         if (!"SUBMITTED".equals(sessionStatus)
	                 && !"ANALYZING".equals(sessionStatus)
	                 && !"COMPLETED".equals(sessionStatus)) {
	
	             throw invalidWrongNote();
	         }
	
	         // 레벨테스트는 객관식만 허용
	         if (!"MULTIPLE_CHOICE".equals(
	                 answer.getQuestion().getQuestionType()
	         )) {
	
	             throw invalidWrongNote();
	         }
	
	         return;
	     }


        // [플랜 학습 연계] 채점 결과 없이 학습 답(study_answer)으로 이어진 오답노트.
        // 학습 답의 할 일 → 플랜 주인이 노트 주인과 같을 때만 통과
        if (note.getGradingResult() == null) {
            StudyAnswer answer = note.getStudyAnswer();
            if (answer == null
                    || answer.getAttempt() == null
                    || answer.getAttempt().getStudy() == null
                    || answer.getAttempt().getStudy().getPlan() == null
                    || answer.getAttempt().getStudy().getPlan().getMember() == null
                    || !Objects.equals(
                            answer.getAttempt().getStudy().getPlan().getMember().getMemberId(),
                            note.getMember().getMemberId()
                    )) {

                throw invalidWrongNote();
            }
            return;
        }

        GradingResult result = note.getGradingResult();

        if (result.getAttempt() == null
                || result.getAttempt().getSubmission() == null
                || result.getQuestion() == null) {

            throw invalidWrongNote();
        }

        ProblemSubmission submission =
                result.getAttempt().getSubmission();

        if (submission.getMember() == null
                || !Objects.equals(
                        submission.getMember().getMemberId(),
                        note.getMember().getMemberId()
                )
                || !"SUCCESS".equals(
                        result.getAttempt().getStatus()
                )
                || !"SUCCESS".equals(result.getStatus())
                || !Boolean.FALSE.equals(
                        result.getIsCorrect()
                )) {

            throw invalidWrongNote();
        }
    }

    // ========================================
    // 8. 현재 재풀이 횟수 조회
    // ========================================
    private int getRetryCount(WrongNote note) {

        Integer retryCount = note.getRetryCount();

        if (retryCount == null
                || retryCount < 0
                || retryCount > MAX_RETRY_COUNT) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "저장된 재풀이 횟수가 올바르지 않습니다."
            );
        }

        return retryCount;
    }

    // ========================================
    // 9. 문제 스냅샷 JSON 변환
    // ========================================
    private JsonNode parseSnapshot(String snapshot) {

        if (snapshot == null || snapshot.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "오답노트 문제 정보가 존재하지 않습니다."
            );
        }

        try {

            JsonNode node = objectMapper.readTree(snapshot);

            if (node == null || !node.isObject()) {

                throw new IllegalArgumentException(
                        "올바르지 않은 문제 스냅샷입니다."
                );
            }

            return node;

        } catch (Exception e) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "오답노트 문제 정보를 변환하지 못했습니다.",
                    e
            );
        }
    }

    // ========================================
    // 10. JSON 문자열 추출
    // ========================================
    private String getText(
            JsonNode node,
            String fieldName
    ) {

        JsonNode value = node.get(fieldName);

        if (value == null
                || value.isNull()
                || !value.isTextual()) {

            return null;
        }

        return value.asText();
    }

    // ========================================
    // 11. 잘못된 오답노트 예외
    // ========================================
    private ResponseStatusException invalidWrongNote() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "재풀이할 수 있는 오답노트가 존재하지 않습니다."
        );
    }
    
    private Long resolveQuestionId(WrongNote note) {

        if (note.getLevelTestAnswer() != null) {

            return note.getLevelTestAnswer()
                    .getQuestion()
                    .getQuestionId();
        }

        if (note.getGradingResult() != null) {

            return note.getGradingResult()
                    .getQuestion()
                    .getQuestionId();
        }

        return null;
    }
    
	 // ========================================
	 // 12. AI 재채점 크레딧 선차감
	 // ========================================
	 @Transactional
	 public String reserveAiRetry(RetryContext context) {
	
	     // 오답노트 쓰기 잠금
	     WrongNote note = wrongNoteRepository
	             .findByIdAndMemberIdForUpdate(
	                     context.getWrongNoteId(),
	                     context.getMemberId()
	             )
	             .orElseThrow(() -> new ResponseStatusException(
	                     HttpStatus.NOT_FOUND,
	                     "오답노트가 존재하지 않습니다."
	             ));
	
	     // 최신 DB 상태 조회
	     entityManager.refresh(
	             note,
	             LockModeType.PESSIMISTIC_WRITE
	     );
	
	     // 출처 및 재풀이 상태 재검증
	     validateProblemWrongNote(note);
	
	     validateRetryState(
	             note,
	             context.getExpectedRetryCount()
	     );
	
	     // 과목별 크레딧 정책 결정
	     String featureCode;
	
	     switch (context.getSubjectCode()) {
	
	         case "KOR":
	         case "ENG":
	             featureCode = "AI_GRADING_DESCRIPTIVE";
	             break;
	
	         case "MATH":
	             featureCode = "AI_GRADING_MATH";
	             break;
	
	         default:
	             throw new ResponseStatusException(
	                     HttpStatus.BAD_REQUEST,
	                     "지원하지 않는 과목입니다."
	             );
	     }
	
	     // 오답노트 및 재풀이 회차별 식별키
	     String baseKey =
	             "WRONG_RETRY:"
	             + context.getWrongNoteId()
	             + ":"
	             + (context.getExpectedRetryCount() + 1);
	
	     int requestNo = 1;
	
	     while (true) {
	
	         String requestKey =
	                 baseKey + ":" + requestNo;
	
	         String eventSuffix =
	                 context.getMemberId()
	                 + ":"
	                 + requestKey;
	
	         boolean used =
	                 creditHistoryRepository.existsByEventKey(
	                         "USE:" + eventSuffix
	                 );
	
	         // 새로운 요청이면 크레딧 선차감
	         if (!used) {
	
	             creditUsageService.reserveInTransaction(
	                     context.getMemberId(),
	                     featureCode,
	                     1,
	                     requestKey
	             );
	
	             return requestKey;
	         }
	
	         // 이미 복구된 요청이면 새로운 번호 사용
	         boolean refunded =
	                 creditHistoryRepository.existsByEventKey(
	                         "REFUND:" + eventSuffix
	                 );
	
	         if (refunded) {
	
	             requestNo++;
	             continue;
	         }
	
	         // 진행 중이거나 이미 완료된 동일 회차 차단
	         throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 "이미 처리 중이거나 완료된 AI 재채점 요청입니다."
	         );
	     }
	 }
}
