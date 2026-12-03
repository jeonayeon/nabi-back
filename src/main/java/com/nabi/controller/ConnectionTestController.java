package com.nabi.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ConnectionTestController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @GetMapping("/api/connection-test")
    public String connectionTest() {

        String dbName = jdbcTemplate.queryForObject(
                "SELECT DATABASE()", String.class);

        return "NABI 연결 성공! DB : " + dbName;
    }
}