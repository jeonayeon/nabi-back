package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.MembershipUser;

public interface MembershipUserRepository extends JpaRepository<MembershipUser, Long> {

}
