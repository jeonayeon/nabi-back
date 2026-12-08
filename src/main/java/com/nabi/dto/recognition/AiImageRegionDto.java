package com.nabi.dto.recognition;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiImageRegionDto {

    private Integer page;   // 원본 페이지 번호

    private Double x;       // 시작 X 좌표

    private Double y;       // 시작 Y 좌표

    private Double width;   // 문항 영역 너비

    private Double height;  // 문항 영역 높이

}