package com.nabi.util;

public class PageInfo {
	private Integer curPage;
	private Integer allPage;
	private Integer startPage;
	private Integer endPage;
	private Long totalCount;
	
	public PageInfo() {}
	
	public PageInfo(Integer curPage) {
		this.curPage = curPage;
	}

	public Integer getCurPage() {
		return curPage;
	}

	public void setCurPage(Integer curPage) {
		this.curPage = curPage;
	}

	public Integer getAllPage() {
		return allPage;
	}

	public void setAllPage(Integer allPage) {
		this.allPage = allPage;
	}

	public Integer getStartPage() {
		return startPage;
	}

	public void setStartPage(Integer startPage) {
		this.startPage = startPage;
	}

	public Integer getEndPage() {
		return endPage;
	}

	public void setEndPage(Integer endPage) {
		this.endPage = endPage;
	}

	public Long getTotalCount() {
		return totalCount;
	}

	public void setTotalCount(Long totalCount) {
		this.totalCount = totalCount;
	}

	@Override
	public String toString() {
		return "PageInfo [curPage=" + curPage + ", allPage=" + allPage + ", startPage=" + startPage + ", endPage="
				+ endPage + "]";
	}
	


	// 관리자
	public static PageInfo of(int curPage, int pageSize, long totalCount) {
	    int allPage = (int) Math.ceil((double) totalCount / pageSize);
	    if (allPage < 1) allPage = 1;
	
	    int blockSize = 10; // 페이지 버튼 10개씩 묶어서 보여줌
	    int startPage = ((curPage - 1) / blockSize) * blockSize + 1;
	    int endPage = Math.min(startPage + blockSize - 1, allPage);
	
	    PageInfo info = new PageInfo(curPage);
	    info.setAllPage(allPage);
	    info.setStartPage(startPage);
	    info.setEndPage(endPage);
        info.setTotalCount(totalCount);  
	    return info;
	}
}
