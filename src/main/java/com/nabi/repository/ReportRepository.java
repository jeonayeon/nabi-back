package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Report;

public interface ReportRepository extends JpaRepository<Report, Long> {

}
