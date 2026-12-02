package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Inquiry;

public interface InquiryRepository extends JpaRepository<Inquiry, Long> {

}
