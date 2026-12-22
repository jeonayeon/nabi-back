package com.nabi.service.mypage;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.dto.RecordFileDto;
import com.nabi.dto.RecordItemDto;
import com.nabi.entity.RecordFile;
import com.nabi.entity.RecordItem;
import com.nabi.repository.RecordFileRepository;
import com.nabi.repository.RecordItemRepository;

@Service
@Transactional // 이 클래스의 메서드는 전부 "한 묶음 작업" → 중간에 실패하면 전부 취소(롤백)
public class RecordServiceImpl implements RecordService {

	@Autowired
	private RecordItemRepository recordItemRepository;
	@Autowired
	private RecordFileRepository recordFileRepository;

	// [학생부 개인정보] 추가: DB 저장 전 원문에 섞인 주민번호 · 전화번호 가리기
	// 파이썬에서 1차로 지우고 오지만, 직접 입력 · 수정한 원문도 있어서 저장 직전에 한 번 더 막음
	private static final Pattern RRN = Pattern.compile("(?<!\\d)\\d{6}\\s*-?\\s*[1-8][\\d*]{6}(?!\\d)");
	private static final Pattern PHONE = Pattern.compile("(?<!\\d)0\\d{1,2}[-.\\s]?\\d{3,4}[-.\\s]?\\d{4}(?!\\d)");

	private String maskPrivate(String text) {
		if(text == null) return null;
		text = RRN.matcher(text).replaceAll("******-*******");
		return PHONE.matcher(text).replaceAll("***-****-****");
	}

	// 전체 목록 가져오기
	// entity를 그대로 보내지 않는 이유 : Member 객체가 통째로 들어있어서 회원 정보가 같이 나가거나
	// JSON 변환 중 에러 날 수 있음 → dto에는 memberId만 있어서 안전
	@Override
	public List<RecordItemDto> getRecordList(Long memberId) throws Exception {
		return recordItemRepository.findByMember_MemberIdOrderByGradePeriodDesc(memberId)
				.stream()						// 리스트를 하나씩 흘려보내고
				.map(r -> r.toDto())			// 하나씩 dto로 바꿔서
				.collect(Collectors.toList());	// 다시 리스트로 모음
		// 항목이 없으면 null이 아니라 빈 리스트 [] → 프론트에서 바로 .map() 해도 에러 안남
	}
	
	// 파일 정보 가져오기
	// 화면 상단에 학생부 파일 → 파일 이름, 올린 날짜 보여주는 용도
	// Optional - 하나 또는 없음 → stream 쓰지 않음
	@Override
	public RecordFileDto getRecordFile(Long memberId) throws Exception {
		return recordFileRepository.findFirstByMember_MemberIdOrderByRecordFileIdDesc(memberId)
				.map(r -> r.toDto()) 	// 있으면 dto로 바꾸기
				.orElse(null); 			// 없으면 null → 프론트 : 아직 올린 파일 없음 처리
		// orElseThrow 사용 안함 : 파일을 올리지 않은 건 오류가 아니라서
	}

	// 항목 추가
	@Override
	public Long regRecordItem(Long memberId, RecordItemDto itemDto) throws Exception {
		// 필수 값 확인 - 탭(어느 칸인지)
		if(itemDto.getTab() == null ||itemDto.getOriginText() == null || itemDto.getOriginText().trim().isEmpty()) {
			throw new Exception("탭 원문 없음");
		}
		// 회원 번호 채우기
		itemDto.setMemberId(memberId);
		// 직접 채운 항목은 파일 번호 없음
		// → 새 파일로 바꿀대 파일 항목만 지우고 남길 수 있음
		itemDto.setRecordFileId(null);
		// [학생부 개인정보] 추가: 원문 속 주민번호 · 전화번호 가리고 저장
		itemDto.setOriginText(maskPrivate(itemDto.getOriginText()));
		// dto → entity로 바꿔서 저장
		RecordItem item = itemDto.toEntity();
		recordItemRepository.save(item);
		// 새로 만든 항목 번호 돌려줌 → 프론트가 그 줄을 수정 삭제할때 사용
		return item.getItemId();
	}

	// 항목 수정
	@Override
	public void modifyRecordItem(Long itemId, Long memberId, RecordItemDto itemDto) throws Exception {
		// 1. 내 항목인지 확인
		RecordItem item = recordItemRepository.findByItemIdAndMember_MemberId(itemId, memberId)
				.orElseThrow(() -> new Exception("학생부 항목 오류"));
		// 2. 원문이 비어 있으면 막기 - origin_text는 DB에서 NOT NULL, 공백만 있는 원문도 의미 없음
		if(itemDto.getOriginText() == null || itemDto.getOriginText().trim().isEmpty()) {
			throw new Exception("원문 없음");
		}
		// 3. 값 바꾸기, save 필요없음
		item.setArea(itemDto.getArea());
		item.setTitle(itemDto.getTitle());
		item.setGradePeriod(itemDto.getGradePeriod());
		item.setOriginText(maskPrivate(itemDto.getOriginText())); // [학생부 개인정보] 수정: 가리고 저장
		// 보낸 값으로 전부 덮어쓰기 → 프론트는 수정할 때 모든 칸을 다 보냄
		
	}

	// 항목 삭제
	@Override
	public void deleteRecordItem(Long itemId, Long memberId) throws Exception {
		// 내 항목인지 확인 후 삭제
		RecordItem item = recordItemRepository.findByItemIdAndMember_MemberId(itemId, memberId)
				.orElseThrow(() -> new Exception("학생부 항목 오류"));
		recordItemRepository.delete(item);	
	}

	// 전체 삭제
	@Override
	public void deleteRecordAll(Long memberId) throws Exception {
		// 항목 삭제 먼저 → 파일 삭제
		recordItemRepository.deleteByMember_MemberId(memberId);
		recordFileRepository.deleteByMember_MemberId(memberId);
		// @Transactional이라 둘 중 하나라도 실패하면 둘 다 취소됨 → 반쪽만 지워지는 일 없음	
	}

	// 학생부 파일 등록
	@Override
	public Integer regRecordFile(Long memberId, String fileName, List<RecordItemDto> items) throws Exception {
		// ai가 나눈 항목들을 받아서 저장 → 저장한 개수 돌려줌
		if(items == null || items.isEmpty()) throw new Exception("학생부 항목 없음");
		
		// 예전 파일에서 읽은 항목만 지우기 - 직접 추가한 항목은 냅둠
		recordItemRepository.deleteByMember_MemberIdAndRecordFileIsNotNull(memberId);
		recordFileRepository.deleteByMember_MemberId(memberId);
		
		// 새 파일 정보 저장 → 번호 받기
		RecordFile file = RecordFileDto.builder()
				.memberId(memberId)
				.fileName(fileName)
				.build()
				.toEntity();
		recordFileRepository.save(file);
		
		// 항목 저장 - 이상한 줄은 건너뜀(탭 없음, 원문 없음)
		int count = 0;
		for (RecordItemDto item : items) {
			if(item.getTab() == null || item.getOriginText() == null || item.getOriginText().trim().isEmpty()) continue;
			// 직접 넣어 둔 같은 항목이 있으면 지우기 → 새 파일 내용으로 대체 (중복 방지)
			recordItemRepository.deleteByMember_MemberIdAndRecordFileIsNullAndTabAndAreaAndGradePeriod(memberId, item.getTab(), item.getArea(), item.getGradePeriod());
			item.setMemberId(memberId);
			// 이 파일에서 읽은 항목이라고 표시
			item.setRecordFileId(file.getRecordFileId());
			// [학생부 개인정보] 추가: 파이썬에서 빠져나온 게 있어도 저장 전에 한 번 더 가림
			item.setOriginText(maskPrivate(item.getOriginText()));
			recordItemRepository.save(item.toEntity());
			count++;
		}
		return count;
		// @Transactional이라 중간에 실패하면 1)의 삭제까지 전부 취소 → 예전 데이터가 날아가지 않음
	}

}
