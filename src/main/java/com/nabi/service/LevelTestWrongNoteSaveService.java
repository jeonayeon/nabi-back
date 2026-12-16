
package com.nabi.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import com.nabi.entity.LevelTestAnswer;
import com.nabi.entity.LevelTestSession;
import com.nabi.entity.Question;
import com.nabi.entity.WrongNote;

import com.nabi.repository.WrongNoteRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LevelTestWrongNoteSaveService {

    private final WrongNoteRepository wrongNoteRepository;

    private final ObjectMapper objectMapper;


    // ========================================
    // 1. 레벨테스트 오답노트 자동 등록
    // ========================================

    @Transactional(propagation = Propagation.MANDATORY)
    public int saveWrongNotes(
            LevelTestSession session,
            List<LevelTestAnswer> answers
    ) {

        if (session == null
                || session.getSessionId() == null
                || session.getMember() == null
                || answers == null
                || answers.isEmpty()) {

            throw new IllegalStateException(
                    "레벨테스트 오답노트 저장 정보가 없습니다."
            );
        }

        List<WrongNote> wrongNotes = new ArrayList<>();

        Set<Long> processedAnswerIds = new HashSet<>();


        for (LevelTestAnswer answer : answers) {

            // 1-1. 세션과 답안 연결 검증
            validateAnswer(session, answer);


            // 1-2. 정답 문항은 등록 제외
            if (Boolean.TRUE.equals(answer.getIsCorrect())) {

                continue;
            }


            // 1-3. 채점되지 않은 답안 차단
            if (!Boolean.FALSE.equals(answer.getIsCorrect())) {

                throw new IllegalStateException(
                        "채점되지 않은 레벨테스트 답안입니다."
                );
            }


            // 1-4. 동일 요청 내부 중복 방지
            if (!processedAnswerIds.add(answer.getAnswerId())) {

                continue;
            }


            // 1-5. 기존 오답노트 중복 등록 방지
            if (wrongNoteRepository
                    .existsByLevelTestAnswer_AnswerId(
                            answer.getAnswerId()
                    )) {

                continue;
            }


            // 1-6. 오답노트 생성
            WrongNote wrongNote =
                    buildWrongNote(session, answer);

            wrongNotes.add(wrongNote);
        }


        // 저장할 오답이 없는 경우
        if (wrongNotes.isEmpty()) {

            return 0;
        }


        // 1-7. 오답노트 일괄 저장
        wrongNoteRepository.saveAll(wrongNotes);

        wrongNoteRepository.flush();


        log.info(
                "레벨테스트 오답노트 저장 완료: "
                + "sessionId={}, savedCount={}",
                session.getSessionId(),
                wrongNotes.size()
        );

        return wrongNotes.size();
    }


    // ========================================
    // 2. 세션 및 답안 연결 정보 검증
    // ========================================

    private void validateAnswer(
            LevelTestSession session,
            LevelTestAnswer answer
    ) {

        if (answer == null
                || answer.getAnswerId() == null
                || answer.getSessionQuestion() == null
                || answer.getSessionQuestion().getSession() == null
                || answer.getSessionQuestion().getQuestion() == null
                || answer.getQuestion() == null) {

            throw new IllegalStateException(
                    "레벨테스트 답안 정보가 올바르지 않습니다."
            );
        }


        // 동일한 세션에 속한 답안인지 확인
        if (!Objects.equals(
                session.getSessionId(),
                answer.getSessionQuestion()
                        .getSession()
                        .getSessionId()
        )) {

            throw new IllegalStateException(
                    "레벨테스트 응시 세션이 일치하지 않습니다."
            );
        }


        // 실제 출제 문항과 답안의 문제 일치 확인
        if (!Objects.equals(
                answer.getQuestion().getQuestionId(),
                answer.getSessionQuestion()
                        .getQuestion()
                        .getQuestionId()
        )) {

            throw new IllegalStateException(
                    "레벨테스트 문제 정보가 일치하지 않습니다."
            );
        }
    }


    // ========================================
    // 3. 오답노트 Entity 생성
    // ========================================

    private WrongNote buildWrongNote(
            LevelTestSession session,
            LevelTestAnswer answer
    ) {

        Question question = answer.getQuestion();

        String answerStatus = getAnswerStatus(answer);


        // 정답 및 해설 존재 여부 검증
        if (question.getCorrectAnswer() == null
                || question.getCorrectAnswer().isBlank()
                || question.getExplanation() == null
                || question.getExplanation().isBlank()) {

            throw new IllegalStateException(
                    "레벨테스트 문제의 정답 또는 해설이 없습니다."
            );
        }


        // 단원명 처리
        String unitName = question.getUnitName();

        if (unitName == null || unitName.isBlank()) {

            unitName = "미분류 단원";
        }


        // 오답 원인 설명
        String reasonType = "INSUFFICIENT_EVIDENCE";

        String errorAnalysis =
                buildErrorAnalysis(answerStatus);


        return WrongNote.builder()

                .member(session.getMember())

                .studyAnswer(null)

                .gradingResult(null)

                .levelTestAnswer(answer)

                .subjectCode(question.getSubjectCode())

                .unitName(unitName)

                .questionSnapshot(
                        buildQuestionSnapshot(
                                session,
                                answer,
                                answerStatus,
                                reasonType,
                                errorAnalysis
                        )
                )

                .originalAnswer(answer.getStudentAnswer())

                .correctAnswer(question.getCorrectAnswer())

                .explanation(question.getExplanation())

                .reasonType(reasonType)

                .errorAnalysis(errorAnalysis)

                .retryCount(0)

                .status("ACTIVE")

                .build();
    }


    // ========================================
    // 4. 오답 상태 분류
    // ========================================

    private String getAnswerStatus(
            LevelTestAnswer answer
    ) {

        String studentAnswer = answer.getStudentAnswer();

        if (studentAnswer == null
                || studentAnswer.isBlank()) {

            return "UNANSWERED";
        }

        if ("UNKNOWN".equals(studentAnswer)) {

            return "UNKNOWN";
        }

        return "WRONG";
    }


    // ========================================
    // 5. 오답 상태별 설명
    // ========================================

    private String buildErrorAnalysis(
            String answerStatus
    ) {

        switch (answerStatus) {

            case "UNKNOWN":

                return "모르겠어요를 선택한 문항입니다. "
                        + "관련 개념을 복습하고 다시 풀어 보세요.";

            case "UNANSWERED":

                return "답안을 선택하지 않은 문항입니다. "
                        + "미응답 원인을 확인하고 다시 풀어 보세요.";

            default:

                return "선택한 답안이 정답과 일치하지 않습니다. "
                        + "객관식 답안만으로 구체적인 오답 원인을 "
                        + "판단하기 어렵습니다.";
        }
    }


    // ========================================
    // 6. 레벨테스트 문제 스냅샷 생성
    // ========================================

    private String buildQuestionSnapshot(

            LevelTestSession session,

            LevelTestAnswer answer,

            String answerStatus,

            String reasonType,

            String errorAnalysis

    ) {

        Question question = answer.getQuestion();

        ObjectNode snapshot =
                objectMapper.createObjectNode();


        // 6-1. 문제 출처 및 식별 정보
        snapshot.put("sourceType", "LEVEL_TEST");

        snapshot.put(
                "sessionId",
                session.getSessionId()
        );

        snapshot.put(
                "levelTestAnswerId",
                answer.getAnswerId()
        );

        snapshot.put(
                "sessionQuestionId",
                answer.getSessionQuestion()
                        .getSessionQuestionId()
        );

        snapshot.put(
                "questionId",
                question.getQuestionId()
        );

        snapshot.put(
                "questionOrder",
                answer.getSessionQuestion()
                        .getQuestionOrder()
        );


        // 6-2. 문제 기본 정보
        snapshot.put(
                "gradeLevel",
                session.getGradeLevel()
        );

        snapshot.put(
                "subjectCode",
                question.getSubjectCode()
                        .getSubjectCode()
        );

        snapshot.put(
                "subjectName",
                question.getSubjectCode()
                        .getName()
        );

        snapshot.put(
                "unitName",
                question.getUnitName()
        );

        snapshot.put(
                "questionType",
                question.getQuestionType()
        );

        snapshot.put(
                "difficulty",
                question.getDifficulty()
        );

        snapshot.put(
                "title",
                question.getTitle()
        );

        snapshot.put(
                "passage",
                question.getPassage()
        );

        snapshot.put(
                "questionText",
                question.getQuestionText()
        );


        // 6-3. 객관식 선택지 JSON 저장
        snapshot.set(
                "choices",
                parseChoices(question.getChoices())
        );


        // 6-4. 학생 응답 상태
        snapshot.put(
                "answerStatus",
                answerStatus
        );

        snapshot.put(
                "studentAnswer",
                answer.getStudentAnswer()
        );


        // 6-5. 채점 관련 메타데이터
        ObjectNode gradingMetadata =
                snapshot.putObject("gradingMetadata");

        gradingMetadata.put(
                "reasonType",
                reasonType
        );

        gradingMetadata.put(
                "errorAnalysis",
                errorAnalysis
        );

        gradingMetadata.put(
                "answerStatus",
                answerStatus
        );


        // 6-6. JSON 문자열 반환
        try {

            return objectMapper.writeValueAsString(
                    snapshot
            );

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                    "레벨테스트 문제 스냅샷 생성에 실패했습니다.",
                    e
            );
        }
    }


    // ========================================
    // 7. 선택지 JSON 변환
    // ========================================

    private JsonNode parseChoices(String choices) {

        if (choices == null || choices.isBlank()) {

            throw new IllegalStateException(
                    "레벨테스트 문제의 선택지가 없습니다."
            );
        }

        try {

            JsonNode node =
                    objectMapper.readTree(choices);

            if (node == null
                    || !node.isArray()
                    || node.size() != 5) {

                throw new IllegalStateException(
                        "레벨테스트 객관식 선택지 구조가 올바르지 않습니다."
                );
            }

            return node;

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                    "레벨테스트 선택지 JSON 변환에 실패했습니다.",
                    e
            );
        }
    }
}
