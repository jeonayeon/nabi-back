-- [통계 상세] 학생부 키워드 - 공유 DB에 한 번 실행 (이미 있으면 그대로 둠)
-- 회원마다 한 줄: 학생부 항목에서 AI가 뽑은 키워드 목록 (JSON 배열 글자)
--   record_count = 뽑을 때의 학생부 항목 수 → 학생부가 바뀌어 수가 달라지면 다시 뽑음
-- 비슷한 성적대 통계 화면 "학생부 키워드" 탭에서 학과 합격자 키워드를 세는 데 씀 (ConsultStatsServiceImpl.statsKeywords)

CREATE TABLE IF NOT EXISTS record_keyword (
  member_id    BIGINT        NOT NULL,
  keywords     VARCHAR(1000) NOT NULL,
  record_count INT           NOT NULL,
  updated_at   DATETIME(6)   NOT NULL,
  PRIMARY KEY (member_id),
  CONSTRAINT fk_record_keyword_member FOREIGN KEY (member_id) REFERENCES member (member_id) ON DELETE CASCADE
);
