package com.nabi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling // @Scheduled 붙은 메서드가 정해진 시간마다 돌게 켜는 스위치
public class NabiApplication {

	public static void main(String[] args) {
		SpringApplication.run(NabiApplication.class, args);
		//111
	}

}
