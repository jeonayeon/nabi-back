
package com.nabi.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import com.nabi.dto.recognition.AiChoiceDto;
import com.nabi.dto.wrongnote.WrongNoteDetailDto;
import com.nabi.dto.wrongnote.WrongNoteListItemDto;
import com.nabi.dto.wrongnote.WrongNoteListResponseDto;

import com.nabi.entity.GradingResult;
import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.StudyAnswer;
import com.nabi.entity.WrongNote;
import com.nabi.entity.LevelTestAnswer;


import com.nabi.repository.WrongNoteRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WrongNoteQueryServiceImpl
        implements WrongNoteQueryService {

    private final WrongNoteRepository wrongNoteRepository;
    private final ObjectMapper objectMapper;

    private static final int MAX_RETRY_COUNT = 3;

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_RESOLVED = "RESOLVED";

    // 재풀이 기능 구현 전까지 false 유지
    private static final boolean RETRY_ENABLED = true;

    // ========================================
    // 1. 오답노트 목록 조회
    // ========================================
    @Override
    public WrongNoteListResponseDto getWrongNotes(
            Long memberId,
            String keyword,
            String subjectCode,
            String learningType,
            String status
    ) {

        // 1-1. 회원 및 검색 조건 검증
        validateMemberId(memberId);

        String normalizedKeyword = normalizeKeyword(keyword);

        String normalizedSubject = normalizeFilter(subjectCode);
        String normalizedLearningType = normalizeFilter(learningType);
        String normalizedStatus = normalizeFilter(status);

        validateFilters(
                normalizedSubject,
                normalizedLearningType,
                normalizedStatus
        );

        // 1-2. 해당 회원의 전체 오답노트 조회
        List<WrongNote> allNotes = wrongNoteRepository
                .findByMember_MemberIdOrderByCreatedAtDesc(memberId)
                .stream()
                .filter(this::isProblemWrongNote)
                .collect(Collectors.toList());

        // 1-3. 전체 통계 계산
        long totalCount = allNotes.size();

        long resolvedCount = allNotes.stream()
                .filter(this::isResolved)
                .count();

        long unresolvedCount = totalCount - resolvedCount;

        // 1-4. 목록 DTO 변환
        List<WrongNoteListItemDto> allItems = allNotes.stream()
                .map(this::buildListItem)
                .collect(Collectors.toList());

        // 1-5. 검색 및 필터링
        List<WrongNoteListItemDto> filteredItems = allItems.stream()
                .filter(item ->
                        matchesKeyword(item, normalizedKeyword))
                .filter(item ->
                        matchesFilter(
                                item.getSubjectCode(),
                                normalizedSubject
                        ))
                .filter(item ->
                        matchesFilter(
                                item.getLearningType(),
                                normalizedLearningType
                        ))
                .filter(item ->
                        matchesFilter(
                                item.getStatus(),
                                normalizedStatus
                        ))
                .collect(Collectors.toList());

        // 1-6. 목록 응답 생성
        return WrongNoteListResponseDto.builder()
                .success(true)
                .totalCount(totalCount)
                .unresolvedCount(unresolvedCount)
                .resolvedCount(resolvedCount)
                .filteredCount(filteredItems.size())
                .wrongNotes(filteredItems)
                .message("오답노트 목록 조회가 완료되었습니다.")
                .build();
    }

    // ========================================
    // 2. 오답노트 상세 조회
    // ========================================
    @Override
    public WrongNoteDetailDto getWrongNoteDetail(
            Long memberId,
            Long wrongNoteId
    ) {

        // 2-1. 회원 및 오답노트 ID 검증
        validateMemberId(memberId);

        if (wrongNoteId == null || wrongNoteId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "오답노트 ID가 올바르지 않습니다."
            );
        }

        // 2-2. 회원 소유권 검증
        WrongNote note = wrongNoteRepository
                .findByWrongNoteIdAndMember_MemberId(
                        wrongNoteId,
                        memberId
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "오답노트가 존재하지 않습니다."
                ));

        // 2-3. 문제풀이 출처의 오답노트인지 확인
        if (!isProblemWrongNote(note)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "조회할 수 있는 오답노트가 존재하지 않습니다."
            );
        }

        // 2-4. 상세 DTO 반환
        return buildDetail(note);
    }

    // ========================================
    // 3. 오답노트 목록 DTO 생성
    // ========================================
    private WrongNoteListItemDto buildListItem(WrongNote note) {

        GradingResult result = note.getGradingResult();

        // [플랜 학습 연계] 학습 오답노트는 채점 결과·제출이 없다
        ProblemSubmission submission = result == null ? null : getSubmission(note);

        JsonNode snapshot = parseSnapshot(note.getQuestionSnapshot());

        String questionNo = resolveQuestionNo(note, snapshot);

        int retryCount = getRetryCount(note);

        boolean answerVisible = isAnswerVisible();

        return WrongNoteListItemDto.builder()
                .wrongNoteId(note.getWrongNoteId())
                .gradingResultId(result == null ? null : result.getResultId())
                .submissionId(submission == null ? null : submission.getSubmissionId())
                .questionId(resolveQuestionId(note))

                .questionNo(questionNo)
                .title(buildTitle(questionNo, note.getUnitName()))
                .questionText(getText(snapshot, "questionText"))
                .subjectCode(getSubjectCode(note))
                .unitName(note.getUnitName())
                // [플랜 학습 연계] 학습 오답노트는 스냅샷의 planType(NAESIN/JEONGSI)
                .learningType(resolveLearningType(note, submission, snapshot))

                .status(note.getStatus())

                // 정답 공개 조건 충족 시에만 오답 원인 반환
                .reasonType(note.getReasonType())

                .retryCount(retryCount)
                .maxRetryCount(MAX_RETRY_COUNT)
                .resolved(isResolved(note))
                .answerVisible(answerVisible)
                .canRetry(canRetry(note))

                .createdAt(note.getCreatedAt())
                .updatedAt(note.getUpdatedAt())
                .build();
    }

    // ========================================
    // 4. 오답노트 상세 DTO 생성
    // ========================================
    private WrongNoteDetailDto buildDetail(WrongNote note) {

        GradingResult result = note.getGradingResult();

        // [플랜 학습 연계] 학습 오답노트는 채점 결과·제출이 없다
        ProblemSubmission submission = result == null ? null : getSubmission(note);

        JsonNode snapshot = parseSnapshot(note.getQuestionSnapshot());

        String questionNo = resolveQuestionNo(note, snapshot);

        int retryCount = getRetryCount(note);

        boolean answerVisible = isAnswerVisible();

        return WrongNoteDetailDto.builder()
                .success(true)

                .wrongNoteId(note.getWrongNoteId())
                .gradingResultId(result == null ? null : result.getResultId())
                .submissionId(submission == null ? null : submission.getSubmissionId())
                .questionId(resolveQuestionId(note))

                .questionNo(questionNo)
                .questionType(getText(snapshot, "questionType"))
                .title(buildTitle(questionNo, note.getUnitName()))

                .subjectCode(getSubjectCode(note))
                .unitName(note.getUnitName())
                // [플랜 학습 연계] 학습 오답노트는 스냅샷의 planType(NAESIN/JEONGSI)
                .learningType(resolveLearningType(note, submission, snapshot))

                .questionText(getText(snapshot, "questionText"))
                .passage(getText(snapshot, "passage"))
                .commonPassage(getText(snapshot, "commonPassage"))

                .choices(parseChoices(snapshot))

                .originalAnswer(note.getOriginalAnswer())
                .studentSolution(getText(snapshot, "studentSolution"))

                // 정답, 해설 및 오답 원인 즉시 공개
                .correctAnswer(note.getCorrectAnswer())
                .explanation(note.getExplanation())
                .reasonType(note.getReasonType())
                .errorAnalysis(note.getErrorAnalysis())

                .retryCount(retryCount)
                .maxRetryCount(MAX_RETRY_COUNT)

                .status(note.getStatus())
                .resolved(isResolved(note))
                .answerVisible(answerVisible)
                .canRetry(canRetry(note))

                .createdAt(note.getCreatedAt())
                .updatedAt(note.getUpdatedAt())

                .message("오답노트 상세 조회가 완료되었습니다.")
                .build();
    }

    // ========================================
    // 5. 문제풀이 출처 오답노트 검증
    // ========================================
    private boolean isProblemWrongNote(WrongNote note) {

        if (note == null
                || note.getMember() == null) {
            return false;
        }
        
        // 레벨테스트 오답노트 검증
        if (note.getLevelTestAnswer() != null) {

            LevelTestAnswer answer = note.getLevelTestAnswer();

            return answer.getSessionQuestion() != null
                    && answer.getSessionQuestion().getSession() != null
                    && answer.getSessionQuestion().getSession().getMember() != null
                    && answer.getQuestion() != null
                    && answer.getSessionQuestion().getQuestion() != null
                    && Objects.equals(
                            answer.getQuestion().getQuestionId(),
                            answer.getSessionQuestion()
                                    .getQuestion().getQuestionId()
                    )
                    && Objects.equals(
                            answer.getSessionQuestion()
                                    .getSession()
                                    .getMember()
                                    .getMemberId(),
                            note.getMember().getMemberId()
                    )
                    && List.of(
                            "SUBMITTED",
                            "ANALYZING",
                            "COMPLETED"
                    ).contains(
                            answer.getSessionQuestion()
                                    .getSession().getStatus()
                    )
                    && Boolean.FALSE.equals(answer.getIsCorrect());
        }

        // [플랜 학습 연계] 채점 결과 없이 학습 답(study_answer)으로 이어진 오답노트도 보여 준다.
        // 학습 답의 할 일 → 플랜 주인이 노트 주인과 같을 때만
        if (note.getGradingResult() == null) {
            StudyAnswer answer = note.getStudyAnswer();
            return answer != null
                    && answer.getAttempt() != null
                    && answer.getAttempt().getStudy() != null
                    && answer.getAttempt().getStudy().getPlan() != null
                    && answer.getAttempt().getStudy().getPlan().getMember() != null
                    && Objects.equals(
                            answer.getAttempt().getStudy().getPlan().getMember().getMemberId(),
                            note.getMember().getMemberId()
                    );
        }

        GradingResult result = note.getGradingResult();

        if (result.getAttempt() == null
                || result.getAttempt().getSubmission() == null
                || result.getQuestion() == null) {
            return false;
        }

        ProblemSubmission submission =
                result.getAttempt().getSubmission();

        return submission.getMember() != null
                && Objects.equals(
                        submission.getMember().getMemberId(),
                        note.getMember().getMemberId()
                )
                && "SUCCESS".equals(result.getAttempt().getStatus())
                && "SUCCESS".equals(result.getStatus())
                && Boolean.FALSE.equals(result.getIsCorrect());
    }

    // ========================================
    // 6. 기존 제출 정보 조회
    // ========================================
    private ProblemSubmission getSubmission(WrongNote note) {

        return note.getGradingResult()
                .getAttempt()
                .getSubmission();
    }

    // ========================================
    // 7. 과목 코드 조회
    // ========================================
    private String getSubjectCode(WrongNote note) {

        if (note.getSubjectCode() == null) {
            return null;
        }

        return note.getSubjectCode().getSubjectCode();
    }

    // ========================================
    // 8. 오답 해결 여부
    // ========================================
    private boolean isResolved(WrongNote note) {

        return STATUS_RESOLVED.equals(note.getStatus());
    }

    // ========================================
    // 9. 재풀이 횟수 조회
    // ========================================
    private int getRetryCount(WrongNote note) {

        if (note.getRetryCount() == null) {
            return 0;
        }

        return Math.max(0, note.getRetryCount());
    }

	 // ========================================
	 // 10. 정답 및 해설 공개 여부
	 // ========================================
	 private boolean isAnswerVisible() {
	
	     // 재풀이 횟수와 관계없이 즉시 공개
	     return true;
	 }

    // ========================================
    // 11. 재풀이 가능 여부
    // ========================================
	 private boolean canRetry(WrongNote note) {
		 
		// 레벨테스트 오답노트 재풀이 허용
		 if (note.getLevelTestAnswer() != null) {

		     return RETRY_ENABLED
		             && isProblemWrongNote(note)
		             && "MULTIPLE_CHOICE".equals(
		                     note.getLevelTestAnswer()
		                             .getQuestion()
		                             .getQuestionType()
		             )
		             && STATUS_ACTIVE.equals(note.getStatus())
		             && getRetryCount(note) < MAX_RETRY_COUNT;
		 }

	    // [플랜 학습 연계] 채점 결과가 없는 학습 오답노트는 상태와 횟수만 본다
	    if (note.getGradingResult() == null && note.getStudyAnswer() != null) {
	        return RETRY_ENABLED
	                && STATUS_ACTIVE.equals(note.getStatus())
	                && getRetryCount(note) < MAX_RETRY_COUNT;
	    }

	    return RETRY_ENABLED
            && note.getGradingResult() != null
            && "SUCCESS".equals(
                    note.getGradingResult().getStatus()
            )
            && Boolean.FALSE.equals(
                    note.getGradingResult().getIsCorrect()
            )
            && STATUS_ACTIVE.equals(note.getStatus())
            && getRetryCount(note) < MAX_RETRY_COUNT;
	}

    // ========================================
    // 12. 오답노트 제목 생성
    // ========================================
    private String buildTitle(
            String questionNo,
            String unitName
    ) {

        String unit = unitName == null || unitName.isBlank()
                ? "단원 미분류"
                : unitName;

        if (questionNo == null || questionNo.isBlank()) {
            return unit;
        }

        return questionNo + "번 · " + unit;
    }

    // ========================================
    // 13. 문제 스냅샷 JSON 변환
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
	 // 14. 객관식 보기 변환
	 // ========================================
	 private List<AiChoiceDto> parseChoices(JsonNode snapshot) {
	
	     JsonNode choicesNode = snapshot.get("choices");
	
	     if (choicesNode == null || choicesNode.isNull()) {
	         return new ArrayList<>();
	     }
	
	     if (!choicesNode.isArray()) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 "객관식 보기 형식이 올바르지 않습니다."
	         );
	     }
	
	     try {
	
	         ArrayNode normalizedChoices =
	                 objectMapper.createArrayNode();
	
	         for (JsonNode choice : choicesNode) {
	
	             if (!choice.isObject()) {
	
	                 throw new IllegalArgumentException(
	                         "올바르지 않은 객관식 보기입니다."
	                 );
	             }
	
	             ObjectNode normalizedChoice = choice.deepCopy();
	
	             // 레벨테스트 value 형식을 기존 no 형식으로 변환
	             if ("LEVEL_TEST".equals(
	                     getText(snapshot, "sourceType")
	             )) {
	
	                 JsonNode no = choice.get("no");
	
	                 if (no == null || no.isNull()) {
	                     no = choice.get("value");
	                 }
	
	                 if (no == null
	                         || !no.asText().matches("[1-5]")) {
	
	                     throw new IllegalArgumentException(
	                             "레벨테스트 보기 번호가 올바르지 않습니다."
	                     );
	                 }
	
	                 normalizedChoice.put(
	                         "no",
	                         Integer.parseInt(no.asText())
	                 );
	
	                 normalizedChoice.remove("value");
	             }
	
	             normalizedChoices.add(normalizedChoice);
	         }
	
	         return objectMapper.convertValue(
	                 normalizedChoices,
	                 new TypeReference<List<AiChoiceDto>>() {}
	         );
	
	     } catch (Exception e) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.INTERNAL_SERVER_ERROR,
	                 "객관식 보기 정보를 변환하지 못했습니다.",
	                 e
	         );
	     }
	 }

    // ========================================
    // 15. JSON 문자열 추출
    // ========================================
    private String getText(
            JsonNode node,
            String fieldName
    ) {

        JsonNode value = node.get(fieldName);

        if (value == null || value.isNull() || !value.isTextual()) {
            return null;
        }

        return value.asText();
    }

    // ========================================
    // 16. 회원 ID 검증
    // ========================================
    private void validateMemberId(Long memberId) {

        if (memberId == null || memberId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증이 필요합니다."
            );
        }
    }

    // ========================================
    // 17. 검색어 정규화
    // ========================================
    private String normalizeKeyword(String keyword) {

        if (keyword == null || keyword.isBlank()) {
            return null;
        }

        String value = keyword.trim();

        if (value.length() > 200) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "검색어는 200자 이하로 입력해 주세요."
            );
        }

        return value.toLowerCase(Locale.ROOT);
    }

    // ========================================
    // 18. 필터값 정규화
    // ========================================
    private String normalizeFilter(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim()
                .toUpperCase(Locale.ROOT);

        if ("ALL".equals(normalized)
                || "전체".equals(normalized)) {
            return null;
        }

        return normalized;
    }

    // ========================================
    // 19. 필터값 검증
    // ========================================
    private void validateFilters(
            String subjectCode,
            String learningType,
            String status
    ) {

        if (subjectCode != null
                && !List.of("KOR", "ENG", "MATH")
                        .contains(subjectCode)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "지원하지 않는 과목 코드입니다."
            );
        }

        if (learningType != null
                && !List.of(
                        "NAESIN",
                        "JEONGSI",
                        "GENERAL",
                        "LEVEL_TEST"
                ).contains(learningType)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "지원하지 않는 문제풀이 유형입니다."
            );
        }

        if (status != null
                && !List.of(STATUS_ACTIVE, STATUS_RESOLVED)
                        .contains(status)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "지원하지 않는 오답노트 상태입니다."
            );
        }
    }

    // ========================================
    // 20. 검색어 일치 여부
    // ========================================
    private boolean matchesKeyword(
            WrongNoteListItemDto item,
            String keyword
    ) {

        if (keyword == null) {
            return true;
        }

        return containsKeyword(item.getTitle(), keyword)
                || containsKeyword(item.getUnitName(), keyword)
                || containsKeyword(item.getQuestionText(), keyword);
    }

    private boolean containsKeyword(
            String value,
            String keyword
    ) {

        return value != null
                && value.toLowerCase(Locale.ROOT)
                        .contains(keyword);
    }

    // ========================================
    // 21. 필터 일치 여부
    // ========================================
    private boolean matchesFilter(
            String value,
            String filter
    ) {

        return filter == null
                || (value != null && filter.equalsIgnoreCase(value));
    }
    

	 // ========================================
	 // 22. 오답노트 출처 조회
	 // ========================================
	 private String resolveLearningType(
	         WrongNote note,
	         ProblemSubmission submission,
	         JsonNode snapshot
	 ) {
	
	     // 레벨테스트 오답
	     if (note.getLevelTestAnswer() != null) {
	         return "LEVEL_TEST";
	     }
	
	     // 일반 문제풀이 오답
	     if (submission != null) {
	         return submission.getLearningType();
	     }
	
	     // 플랜 학습 오답
	     return getText(snapshot, "planType");
	 }
	
	
	 // ========================================
	 // 23. 오답노트 문제 ID 조회
	 // ========================================
	 private Long resolveQuestionId(WrongNote note) {
	
	     // 레벨테스트 문제
	     if (note.getLevelTestAnswer() != null) {
	
	         return note.getLevelTestAnswer()
	                 .getQuestion()
	                 .getQuestionId();
	     }
	
	     // 일반 문제풀이 문제
	     if (note.getGradingResult() != null
	             && note.getGradingResult().getQuestion() != null) {
	
	         return note.getGradingResult()
	                 .getQuestion()
	                 .getQuestionId();
	     }
	
	     return null;
	 }
	
	
	 // ========================================
	 // 24. 오답노트 문항 번호 조회
	 // ========================================
	 private String resolveQuestionNo(
	         WrongNote note,
	         JsonNode snapshot
	 ) {
	
	     // 레벨테스트 문항 번호
	     if (note.getLevelTestAnswer() != null) {
	
	         return String.valueOf(
	                 note.getLevelTestAnswer()
	                         .getSessionQuestion()
	                         .getQuestionOrder()
	         );
	     }
	
	     // 기존 문제풀이 문항 번호
	     return getText(snapshot, "questionNo");
	 }

}
