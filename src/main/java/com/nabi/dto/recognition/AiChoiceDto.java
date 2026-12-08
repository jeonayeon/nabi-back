package com.nabi.dto.recognition;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChoiceDto {

    private Integer no;    // 보기 번호

    private String text;   // 보기 내용

}