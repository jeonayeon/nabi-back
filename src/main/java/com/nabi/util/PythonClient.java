package com.nabi.util;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
public class PythonClient {

    @Value("${pythonURL}")
    private String pythonUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    public Map<String, Object> post(String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("application", "json", StandardCharsets.UTF_8));

        HttpEntity<Object> entity = new HttpEntity<>(body, headers);
        return restTemplate.postForObject(pythonUrl + path, entity, Map.class);
    }
}