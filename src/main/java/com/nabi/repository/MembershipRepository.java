package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Membership;

public interface MembershipRepository extends JpaRepository<Membership, Long> {

}
