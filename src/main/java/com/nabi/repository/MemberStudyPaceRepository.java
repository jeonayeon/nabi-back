package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.MemberStudyPace;

public interface MemberStudyPaceRepository extends JpaRepository<MemberStudyPace, Long> {

	List<MemberStudyPace> findByMember_MemberId(Long memberId);

	Optional<MemberStudyPace> findByMember_MemberIdAndSubjectCodeAndPaceKind(Long memberId, String subjectCode, String paceKind);
}
