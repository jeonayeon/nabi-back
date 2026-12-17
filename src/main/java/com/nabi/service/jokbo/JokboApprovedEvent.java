package com.nabi.service.jokbo;

public class JokboApprovedEvent {
	/**
	 * "이 족보가 승인됐다" 신호
	 * - 관리자 승인 메서드가 보내고(publishEvent), JokboAutoAnalyzer가 받아서 바로 분석함
	 * - 족보 번호 하나만 담음
	 */
	
	private final Long jokboId;
	
	public JokboApprovedEvent(Long jokboId) {
		this.jokboId = jokboId;
	}
	
	public Long getJokboId() {
		return jokboId;
	}
}
