package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Card;

public interface CardRepository extends JpaRepository<Card, Long> {

}
