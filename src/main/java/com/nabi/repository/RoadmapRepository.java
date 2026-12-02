package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Roadmap;

public interface RoadmapRepository extends JpaRepository<Roadmap, Long> {

}
