package com.nabi.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Expression;
import javax.persistence.criteria.Join;
import javax.persistence.criteria.JoinType;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;

import org.springframework.stereotype.Repository;
import com.nabi.entity.WrongNote;

/** 오답노트 목록 전용 DB 페이징. 상세·재풀이 저장용 Repository는 그대로 유지한다. */
@Repository
public class WrongNotePagingRepository {

    @PersistenceContext
    private EntityManager em;

    public long count(Long memberId, String keyword, String subject,
                      String learningType, String status) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<WrongNote> root = query.from(WrongNote.class);
        query.select(cb.count(root));
        query.where(conditions(cb, root, memberId, keyword, subject, learningType, status));
        return em.createQuery(query).getSingleResult();
    }

    public List<WrongNote> findPage(Long memberId, String keyword, String subject,
                                    String learningType, String status, int page, int size) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<WrongNote> query = cb.createQuery(WrongNote.class);
        Root<WrongNote> root = query.from(WrongNote.class);
        query.select(root);
        query.where(conditions(cb, root, memberId, keyword, subject, learningType, status));
        // 미해결 문항 우선, 해결 문항은 뒤로 정렬
        query.orderBy(

                cb.asc(
                        cb.<Integer>selectCase()
                                .when(
                                        cb.equal(root.get("status"), "RESOLVED"),
                                        1
                                )
                                .otherwise(0)
                ),

                // 같은 상태에서는 최신 등록순
                cb.desc(root.get("createdAt")),

                // 등록 시간이 동일할 경우 ID 내림차순
                cb.desc(root.get("wrongNoteId"))
        );

        return em.createQuery(query)
                .setFirstResult(Math.multiplyExact(page, size))
                .setMaxResults(size)
                .getResultList();
    }

    private Predicate[] conditions(CriteriaBuilder cb, Root<WrongNote> w,
                                   Long memberId, String keyword, String subject,
                                   String learningType, String status) {
        // To-one LEFT JOIN: 일반 문제풀이 / 레벨테스트 / 플랜 오답 모두 유지
        Join<?, ?> la = w.join("levelTestAnswer", JoinType.LEFT);
        Join<?, ?> lq = la.join("sessionQuestion", JoinType.LEFT);
        Join<?, ?> ls = lq.join("session", JoinType.LEFT);
        Join<?, ?> originalQuestion = la.join("question", JoinType.LEFT);
        Join<?, ?> sessionQuestion = lq.join("question", JoinType.LEFT);
        Join<?, ?> lm = ls.join("member", JoinType.LEFT);

        Join<?, ?> gr = w.join("gradingResult", JoinType.LEFT);
        Join<?, ?> ga = gr.join("attempt", JoinType.LEFT);
        Join<?, ?> submission = ga.join("submission", JoinType.LEFT);
        Join<?, ?> submissionMember = submission.join("member", JoinType.LEFT);
        Join<?, ?> grQuestion = gr.join("question", JoinType.LEFT);

        Join<?, ?> sa = w.join("studyAnswer", JoinType.LEFT);
        Join<?, ?> studyAttempt = sa.join("attempt", JoinType.LEFT);
        Join<?, ?> study = studyAttempt.join("study", JoinType.LEFT);
        Join<?, ?> plan = study.join("plan", JoinType.LEFT);
        Join<?, ?> planMember = plan.join("member", JoinType.LEFT);

        Predicate hasLevel = cb.isNotNull(la.get("answerId"));
        // Association null checks preserve original branch precedence.
        Predicate noLevel = cb.isNull(w.get("levelTestAnswer"));
        Predicate hasGrading = cb.isNotNull(gr.get("resultId"));
        Predicate levelValid = cb.and(hasLevel,
                cb.equal(originalQuestion.get("questionId"), sessionQuestion.get("questionId")),
                cb.equal(lm.get("memberId"), memberId),
                ls.get("status").in("SUBMITTED", "ANALYZING", "COMPLETED"),
                cb.isFalse(la.<Boolean>get("isCorrect")));

        Predicate planValid = cb.and(noLevel, cb.isNull(w.get("gradingResult")),
                cb.equal(planMember.get("memberId"), memberId));

        Predicate gradingValid = cb.and(noLevel, hasGrading,
                cb.isNotNull(grQuestion.get("questionId")),
                cb.equal(submissionMember.get("memberId"), memberId),
                cb.equal(ga.get("status"), "SUCCESS"),
                cb.equal(gr.get("status"), "SUCCESS"),
                cb.isFalse(gr.<Boolean>get("isCorrect")));

        List<Predicate> filters = new ArrayList<>();
        filters.add(cb.equal(w.get("member").get("memberId"), memberId));
        filters.add(cb.or(levelValid, planValid, gradingValid));

        if (subject != null) {
            Expression<String> code = w.get("subjectCode").get("subjectCode");
            if ("KOR".equals(subject)) {
                filters.add(code.in("KOR", "KOREAN"));
            } else if ("ENG".equals(subject)) {
                filters.add(code.in("ENG", "ENGLISH"));
            } else {
                filters.add(cb.equal(code, subject));
            }
        }

        if (status != null) {
            filters.add(cb.equal(w.get("status"), status));
        }

        if (learningType != null) {
            if ("LEVEL_TEST".equals(learningType)) {
                filters.add(hasLevel);
            } else {
                filters.add(cb.and(noLevel, cb.or(
                        cb.and(hasGrading, cb.equal(submission.get("learningType"), learningType)),
                        cb.and(cb.isNull(w.get("gradingResult")),
                            cb.equal(jsonText(cb, w, "$.planType"), learningType))
                )));
            }
        }

        if (keyword != null) {
            Expression<String> unitName = w.get("unitName");
            Expression<String> unit = cb.<String>selectCase()
                    .when(cb.or(cb.isNull(unitName), cb.equal(cb.trim(unitName), "")), "단원 미분류")
                    .otherwise(unitName);
            Expression<String> questionNo = cb.<String>selectCase()
                    .when(hasLevel, lq.get("questionOrder").as(String.class))
                    .otherwise(jsonText(cb, w, "$.questionNo"));
            Expression<String> title = cb.<String>selectCase()
                    .when(cb.or(cb.isNull(questionNo), cb.equal(cb.trim(questionNo), "")), unit)
                    .otherwise(cb.concat(cb.concat(questionNo, "번 · "), unit));

            String term = keyword.toLowerCase(Locale.ROOT);
            filters.add(cb.or(
                    cb.gt(cb.locate(cb.lower(title), term), 0),
                    cb.gt(cb.locate(cb.lower(unitName), term), 0),
                    cb.gt(cb.locate(cb.lower(jsonText(cb, w, "$.questionText")), term), 0)
            ));
        }
        return filters.toArray(new Predicate[0]);
    }

    private Expression<String> jsonText(CriteriaBuilder cb, Root<WrongNote> root,
                                        String path) {
        Expression<String> snapshot = root.get("questionSnapshot");
        Expression<String> safeSnapshot = cb.<String>selectCase()
                .when(cb.equal(cb.function("JSON_VALID", Integer.class, snapshot), 1), snapshot)
                .otherwise("{}");
        Expression<String> value =
                cb.function("JSON_EXTRACT", String.class, safeSnapshot, cb.literal(path));
        // Java getText()처럼 JSON 문자열만 검색에 사용
        return cb.<String>selectCase()
                .when(cb.equal(cb.function("JSON_TYPE", String.class, value), "STRING"),
                        cb.function("JSON_UNQUOTE", String.class, value))
                .otherwise(cb.nullLiteral(String.class));
    }
}
