
package com.nabi.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.GradingResult;
import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.WrongNote;
import com.nabi.repository.WrongNoteRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class WrongNoteSaveService {

    private final WrongNoteRepository wrongNoteRepository;
    private final ObjectMapper objectMapper;

    // ========================================
    // 1. 채점 결과 기반 오답노트 자동 저장
    // ========================================
    @Transactional(propagation = Propagation.MANDATORY)
    public int saveWrongNotes(
            ProblemSubmission submission,
            List<GradingResult> gradingResults
    ) {

        if (submission == null
                || submission.getMember() == null
                || submission.getSubjectCode() == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "오답노트 저장에 필요한 제출 정보가 없습니다."
            );
        }

        if (gradingResults == null || gradingResults.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "저장된 채점 결과가 존재하지 않습니다."
            );
        }

        List<WrongNote> wrongNotes = new ArrayList<>();

        for (GradingResult result : gradingResults) {

            // 제출 및 채점 결과 연결 검증
            validateGradingResult(submission, result);

            // 정상 채점된 오답 문항만 저장
            if (!"SUCCESS".equals(result.getStatus())
                    || !Boolean.FALSE.equals(result.getIsCorrect())) {
                continue;
            }

            // 기존 오답노트 중복 저장 방지
            if (wrongNoteRepository.existsByGradingResult_ResultId(
                    result.getResultId())) {
                continue;
            }

            // 오답노트 Entity 생성
            WrongNote wrongNote = buildWrongNote(submission, result);

            wrongNotes.add(wrongNote);
        }

        // 저장할 오답이 없는 경우
        if (wrongNotes.isEmpty()) {
            return 0;
        }

        // 오답노트 일괄 저장
        wrongNoteRepository.saveAll(wrongNotes);
        wrongNoteRepository.flush();

        log.info(
                "오답노트 저장 완료: submissionId={}, savedCount={}",
                submission.getSubmissionId(),
                wrongNotes.size()
        );

        return wrongNotes.size();
    }

    // ========================================
    // 2. 채점 결과 연결 정보 검증
    // ========================================
    private void validateGradingResult(
            ProblemSubmission submission,
            GradingResult result
    ) {

        if (result == null
                || result.getResultId() == null
                || result.getAttempt() == null
                || result.getAttempt().getSubmission() == null
                || !Objects.equals(
                        submission.getSubmissionId(),
                        result.getAttempt().getSubmission().getSubmissionId()
                )) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "오답노트의 채점 결과 정보가 일치하지 않습니다."
            );
        }
    }

    // ========================================
    // 3. 오답노트 Entity 생성
    // ========================================
    private WrongNote buildWrongNote(
            ProblemSubmission submission,
            GradingResult result
    ) {

        JsonNode snapshot = parseSnapshot(result.getQuestionSnapshot());

        JsonNode gradingMetadata = snapshot.path("gradingMetadata");

        // AI 오답 원인 및 상세 분석 추출
        String reasonType = getText(gradingMetadata, "reasonType");
        String errorAnalysis = getText(gradingMetadata, "errorAnalysis");

        // 오답 원인 정보가 없는 경우
        if (reasonType == null || reasonType.isBlank()) {
            reasonType = "INSUFFICIENT_EVIDENCE";
        }

        if (reasonType.length() > 30) {
            reasonType = "INSUFFICIENT_EVIDENCE";
        }

        if (errorAnalysis == null || errorAnalysis.isBlank()) {
            errorAnalysis = "오답 원인을 구체적으로 판단할 근거가 부족합니다.";
        }

        // 정상 채점된 오답의 정답 및 해설 검증
        if (result.getCorrectAnswer() == null
                || result.getCorrectAnswer().isBlank()
                || result.getExplanation() == null
                || result.getExplanation().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "오답노트 저장에 필요한 정답 또는 해설이 없습니다."
            );
        }

        return WrongNote.builder()
                .member(submission.getMember())
                .gradingResult(result)
                .studyAnswer(null)
                .levelTestAnswer(null)
                .unitName(result.getUnitName())
                .subjectCode(submission.getSubjectCode())
                .questionSnapshot(result.getQuestionSnapshot())
                .originalAnswer(result.getStudentAnswer())
                .correctAnswer(result.getCorrectAnswer())
                .explanation(result.getExplanation())
                .reasonType(reasonType)
                .errorAnalysis(errorAnalysis)
                .retryCount(0)
                .status("ACTIVE")
                .build();
    }

    // ========================================
    // 4. 채점 문제 스냅샷 변환
    // ========================================
    private JsonNode parseSnapshot(String snapshot) {

        if (snapshot == null || snapshot.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "오답노트 문제 스냅샷이 존재하지 않습니다."
            );
        }

        try {
            JsonNode node = objectMapper.readTree(snapshot);

            if (node == null || !node.isObject()) {
                throw new IllegalArgumentException(
                        "올바르지 않은 스냅샷 구조입니다."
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
    // 5. JSON 문자열 데이터 추출
    // ========================================
    private String getText(JsonNode node, String fieldName) {

        JsonNode value = node.get(fieldName);

        if (value == null || value.isNull() || !value.isTextual()) {
            return null;
        }

        return value.asText();
    }
}
