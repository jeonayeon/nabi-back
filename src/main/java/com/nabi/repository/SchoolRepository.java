package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.dto.SchoolDto;
import com.nabi.entity.School;

public interface SchoolRepository extends JpaRepository<School, Long> {
	List<School> findTop20ByNameContainingOrderByNameAsc(String name); // 맞는 학교 중 앞에서 20개만 가져오기

	@Query("select new com.nabi.dto.SchoolDto(s.schoolId, s.name) from School s where s.name like %:keyword%")
	List<SchoolDto> findSchoolDtoByNameContaining(@Param("keyword") String keyword);
	
	Optional<School> findBySchoolCodeAndOfficeCode(String schoolCode, String officeCode);
}
