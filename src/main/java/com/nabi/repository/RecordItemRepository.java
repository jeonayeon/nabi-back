package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.RecordItem;

public interface RecordItemRepository extends JpaRepository<RecordItem, Long> {

}
