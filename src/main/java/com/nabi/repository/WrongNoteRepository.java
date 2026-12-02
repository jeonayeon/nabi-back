package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.WrongNote;

public interface WrongNoteRepository extends JpaRepository<WrongNote, Long> {

}
