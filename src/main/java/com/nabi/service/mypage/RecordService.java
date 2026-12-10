package com.nabi.service.mypage;

import java.util.List;

import com.nabi.dto.RecordFileDto;
import com.nabi.dto.RecordItemDto;

//학생부 기능 목록 - "무슨 기능이 있는지"만 적어 둔 약속
//컨트롤러는 이 인터페이스만 알고, 실제 동작은 RecordServiceImpl이 함
public interface RecordService {
	// 항목 전체 목록
	List<RecordItemDto> getRecordList(Long memberId) throws Exception;
	// 올린 파일 정보
	RecordFileDto getRecordFile(Long memberId) throws Exception;
	// 항목 직접 추가
	Long regRecordItem(Long memberId, RecordItemDto itemDto) throws Exception;
	// 항목 수정
	void modifyRecordItem(Long itemId, Long memberId, RecordItemDto itemDto) throws Exception;
	// 항목 삭제
	void deleteRecordItem(Long itemId, Long memberId) throws Exception;
	// 전체 삭제(파일+항목)
	void deleteRecordAll(Long memberId) throws Exception;
	// 학생부 파일 등록
	Integer regRecordFile(Long memberId, String fileName, List<RecordItemDto> items) throws Exception;
}
