package com.nabi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling // @Scheduled 붙은 메서드가 정해진 시간마다 돌게 켜는 스위치
@EnableAsync // 승인 즉시 분석을 따로 돌려서 관리자 화면이 기다리지 않게
public class NabiApplication {

	public static void main(String[] args) {
		SpringApplication.run(NabiApplication.class, args);
	}

}
