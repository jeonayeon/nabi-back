package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.RecordItem;

public interface RecordItemRepository extends JpaRepository<RecordItem, Long> {
	// 내 학생부 항목 전체 가져오기
	// SQL: SELECT * FROM record_item WHERE member_id=? ORDER BY grade_period, item_id
	List<RecordItem> findByMember_MemberIdOrderByGradePeriodDesc(Long memberId);
	
	// 항목 하나 찾기 + 본인 확인
	// Optional: 결과가 없을 수도 있다는 뜻 → Service에서 orElseThrow로 처리
	Optional<RecordItem> findByItemIdAndMember_MemberId(Long itemId, Long memberId);
	
	// 전체 삭제 - 내 항목 전부 지우기
	// SQL: DELETE FROM record_item WHERE member_id=?
	void deleteByMember_MemberId(Long memberId);
	
	// 새 파일로 바꾸기 - 파일에서 읽은 항목만 지우기, 직접 추가한 건 냅둠
	// RecordFileIsNotNull → record_file_id IS NOT NULL
	void deleteByMember_MemberIdAndRecordFileIsNotNull(Long memberId);
	
	// 직접 추가한 항목 중 같은 탭, 구분, 학년인 것 지우기
	void deleteByMember_MemberIdAndRecordFileIsNullAndTabAndAreaAndGradePeriod(
			Long memberId, String tab, String area, String gradePeriod);

	// [통계 상세] 추가: 합격자 여러 명의 학생부 항목 - 영역별 개수 비교용
	List<RecordItem> findByMember_MemberIdIn(java.util.Collection<Long> memberIds);
}
