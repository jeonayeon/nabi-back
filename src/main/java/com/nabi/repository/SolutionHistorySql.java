package com.nabi.repository;

final class SolutionHistorySql {
    private SolutionHistorySql() {}
    static final String ROWS =
            "SELECT r.result_id id,a.attempt_id attempt,p.submission_id submission,q.question_id question_id,q.question_no num, " +
            "p.learning_type source,p.subject_code subject_code,sub.name subject_name,r.unit_name unit,q.question_text body, " +
            "r.is_correct correct,p.study_id study,pl.plan_id plan_id,pl.plan_type plan_type,a.finished_at recorded, " +
            "'UPLOAD' origin,q.sort_no seq " +
            "FROM grading_result r " +
            "JOIN grading_attempt a ON r.attempt_id = a.attempt_id " +
            "JOIN problem_submission p ON a.submission_id = p.submission_id " +
            "JOIN submitted_question q ON r.question_id = q.question_id AND q.submission_id = p.submission_id " +
            "LEFT " +
            "JOIN subject sub ON p.subject_code = sub.subject_code " +
            "LEFT " +
            "JOIN study st ON p.study_id = st.study_id " +
            "LEFT " +
            "JOIN plan pl ON st.plan_id = pl.plan_id AND pl.member_id = p.member_id " +
            "WHERE p.member_id = :memberId " +
            "AND a.status = 'SUCCESS' AND r.status = 'SUCCESS' AND r.is_correct IS NOT NULL " +
            "AND a.finished_at >= :startDateTime AND a.finished_at < :endDateTime " +
            "AND NOT EXISTS ( SELECT 1 FROM grading_result old_r " +
            "JOIN grading_attempt old_a ON old_r.attempt_id = old_a.attempt_id " +
            "WHERE old_a.submission_id = a.submission_id AND old_r.question_id = r.question_id AND old_a.status = 'SUCCESS' AND old_r.status = 'SUCCESS' AND old_r.is_correct IS NOT NULL AND ( old_a.finished_at < a.finished_at OR ( old_a.finished_at = a.finished_at AND old_a.attempt_id < a.attempt_id ) ) ) " +
            "UNION ALL " +
            "SELECT ans.answer_id,a.attempt_id,NULL,pr.study_problem_id,pr.problem_no,pl.plan_type,sp.subject_code, " +
            "sub.name,pr.unit_name,pr.stem,ans.is_correct,st.study_id,pl.plan_id,pl.plan_type,a.submitted_at,'PLAN',pr.problem_no " +
            "FROM study_attempt a JOIN study_answer ans ON ans.attempt_id=a.attempt_id " +
            "JOIN study_problem pr ON pr.study_problem_id=ans.study_problem_id AND pr.study_id=a.study_id " +
            "JOIN study st ON st.study_id=a.study_id JOIN plan pl ON pl.plan_id=st.plan_id " +
            "JOIN subject_plan sp ON sp.s_plan_id=st.s_plan_id LEFT JOIN subject sub ON sub.subject_code=sp.subject_code " +
            "WHERE pl.member_id=:memberId AND a.attempt_type='FIRST' AND ans.is_correct IS NOT NULL " +
            "AND ans.answer_status IN ('CORRECT','WRONG','UNKNOWN') AND pl.plan_type IN ('NAESIN','JEONGSI') " +
            "AND a.submitted_at>=:startDateTime AND a.submitted_at<:endDateTime " +
            "UNION ALL " +
            "SELECT ans.answer_id,s.session_id,NULL,q.question_id,sq.question_order,'LEVEL_TEST',q.subject_code,sub.name, " +
            "q.unit_name,q.question_text,ans.is_correct,NULL,NULL,NULL,s.submitted_at,'LEVEL_TEST',sq.question_order " +
            "FROM level_test_session s JOIN level_test_session_question sq ON sq.session_id=s.session_id " +
            "JOIN level_test_answer ans ON ans.session_question_id=sq.session_question_id AND ans.question_id=sq.question_id " +
            "JOIN question q ON q.question_id=sq.question_id LEFT JOIN subject sub ON sub.subject_code=q.subject_code " +
            "WHERE s.member_id=:memberId AND s.status IN ('SUBMITTED','ANALYZING','COMPLETED') AND ans.is_correct IS NOT NULL " +
            "AND NULLIF(TRIM(ans.student_answer),'') IS NOT NULL " +
            "AND s.submitted_at>=:startDateTime AND s.submitted_at<:endDateTime ";
    static final String FILTERS =
            "WHERE (:learningType IS NULL OR h.source=:learningType) " +
            "AND (:subjectCode IS NULL OR (CASE h.subject_code WHEN 'KOR' THEN 'KOREAN' WHEN 'ENG' THEN 'ENGLISH' ELSE h.subject_code END)=:subjectCode) " +
            "AND (:planType IS NULL OR h.plan_type=:planType) " +
            "AND (:keyword IS NULL OR LOCATE(:keyword,h.body)>0 OR LOCATE(:keyword,h.unit)>0) ";
    static final String FROM = " FROM (" + ROWS + ") h ";
}
