package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.RecordFile;

public interface RecordFileRepository extends JpaRepository<RecordFile, Long> {

}
