package com.nabi.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = "recognitionExecutor")
    public Executor recognitionExecutor() {

        ThreadPoolTaskExecutor executor =
                new ThreadPoolTaskExecutor();

        // 기본 실행 스레드 수
        executor.setCorePoolSize(1);

        // 최대 실행 스레드 수
        executor.setMaxPoolSize(2);

        // 대기 가능한 작업 수
        executor.setQueueCapacity(20);

        // 스레드 이름
        executor.setThreadNamePrefix("recognition-");

        // 대기열 초과 시 예외 발생
        executor.setRejectedExecutionHandler(
            new ThreadPoolExecutor.AbortPolicy()
        );

        // 서버 종료 시 진행 중인 작업 처리
        executor.setWaitForTasksToCompleteOnShutdown(true);

        executor.setAwaitTerminationSeconds(30);

        executor.initialize();

        return executor;
    }

}