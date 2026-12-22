-- [통계 상세] 시연용 - 합격자 학생부 항목 넣기 (공유 DB에 한 번 실행)
-- 대상: 수시 합격 인증이 승인(APPROVED)된 회원 중 학생부(record_item)가 하나도 없는 회원만
--   → 이미 학생부가 있는 회원은 건드리지 않음 · 다시 실행해도 학생부가 생긴 회원은 빠져서 두 번 안 들어감
-- 학과 이름에 약 · 의 · 간호 · 생명 · 화학 · 보건이 들어가면 바이오 · 의약 활동, 나머지는 일반 활동
-- 회원마다 일부만 들어가게(MOD) 해서 "합격자 중 몇 %"가 학과마다 다르게 나옴
-- origin_text 앞에 [시연용]을 붙여 둠 → 지울 때: DELETE FROM record_item WHERE origin_text LIKE '[시연용]%';
-- 넣은 다음 합격자 통계 화면에서 학과를 누르면 키워드를 AI로 뽑아 record_keyword에 저장함

INSERT INTO record_item (member_id, record_file_id, tab, area, title, grade_period, origin_text, created_at, updated_at)
SELECT p.member_id, NULL, t.tab, t.area, t.title, t.gp, CONCAT('[시연용] ', t.title), NOW(6), NOW(6)
FROM (
  SELECT DISTINCT ar.member_id,
    CASE WHEN ar.major_name LIKE '%약%' OR ar.major_name LIKE '%의%' OR ar.major_name LIKE '%간호%'
           OR ar.major_name LIKE '%생명%' OR ar.major_name LIKE '%화학%' OR ar.major_name LIKE '%보건%'
         THEN 'BIO' ELSE 'GEN' END AS field
  FROM admission_result ar
  WHERE ar.result = 'PASS'
    AND ar.verification_status = 'APPROVED'
    AND ar.adm_period = 'SUSI'
    AND NOT EXISTS (SELECT 1 FROM record_item ri WHERE ri.member_id = ar.member_id)
) p
JOIN (
  -- 바이오 · 의약 계열
  SELECT 'BIO' AS field, 1 AS n, 'CREATIVE' AS tab, '진로활동' AS area, '신약 개발 과정 탐구 보고서 작성' AS title, '고2 1학기' AS gp
  UNION ALL SELECT 'BIO', 2, 'CREATIVE', '진로활동',       '약사 직업 인터뷰를 통한 진로 탐색',          '고1 2학기'
  UNION ALL SELECT 'BIO', 3, 'CREATIVE', '동아리활동',     '생명과학 실험 동아리 효소 활성 실험',         '고2 1학기'
  UNION ALL SELECT 'BIO', 4, 'CREATIVE', '동아리활동',     '약물 부작용 사례 조사 및 발표',              '고2 2학기'
  UNION ALL SELECT 'BIO', 5, 'CREATIVE', '자율·자치활동', '교내 보건 캠페인 기획 및 운영',              '고1 1학기'
  UNION ALL SELECT 'BIO', 6, 'CREATIVE', '자율·자치활동', '지역 요양원 의료 봉사 참여',                 '고2 2학기'
  UNION ALL SELECT 'BIO', 7, 'SUBJECT',  '화학',           '아스피린 합성 원리와 반응 조건 탐구',         '고2 1학기'
  UNION ALL SELECT 'BIO', 8, 'SUBJECT',  '생명과학',       '약물이 세포막을 통과하는 원리 탐구',          '고2 2학기'
  UNION ALL SELECT 'BIO', 9, 'SUBJECT',  '영어',           '항생제 내성 관련 영어 기사 요약 발표',        '고2 1학기'
  UNION ALL SELECT 'BIO', 10, 'SUBJECT', '수학',           '미분을 이용한 약물 혈중 농도 변화 모델링',     '고3 1학기'
  UNION ALL SELECT 'BIO', 11, 'SUBJECT', '국어',           '생명윤리 쟁점 토론 및 논설문 작성',           '고2 2학기'
  -- 그 밖의 학과
  UNION ALL SELECT 'GEN', 1, 'CREATIVE', '진로활동',       '희망 전공 관련 대학 학과 탐방 보고서',        '고2 1학기'
  UNION ALL SELECT 'GEN', 2, 'CREATIVE', '동아리활동',     '독서 토론 동아리 운영 및 발표',              '고1 2학기'
  UNION ALL SELECT 'GEN', 3, 'CREATIVE', '동아리활동',     '공공 데이터 분석 프로젝트',                 '고2 2학기'
  UNION ALL SELECT 'GEN', 4, 'CREATIVE', '자율·자치활동', '학급 자치회 회장으로 학급 규칙 개선',          '고1 1학기'
  UNION ALL SELECT 'GEN', 5, 'CREATIVE', '자율·자치활동', '지역 아동센터 학습 멘토링 봉사',              '고2 1학기'
  UNION ALL SELECT 'GEN', 6, 'SUBJECT',  '사회',           '지역 환경 문제 조사와 해결 방안 제안',        '고2 1학기'
  UNION ALL SELECT 'GEN', 7, 'SUBJECT',  '수학',           '통계로 본 청소년 수면 시간 분석',             '고2 2학기'
  UNION ALL SELECT 'GEN', 8, 'SUBJECT',  '영어',           '영어 시사 기사 읽고 토론하기',               '고2 2학기'
  UNION ALL SELECT 'GEN', 9, 'SUBJECT',  '국어',           '미디어 리터러시 주제 탐구 보고서',            '고3 1학기'
) t ON t.field = p.field
-- 회원마다 3개 중 2개꼴로만 들어감 (전원 100%가 되지 않게)
WHERE MOD(p.member_id + t.n, 3) <> 0;
