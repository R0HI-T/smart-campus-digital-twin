package com.smartcampus.smart_campus.entity;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampusRepository extends JpaRepository<CampusEntity, Long> {

    boolean existsByCollegeCode(int collegeCode);

    Optional<CampusEntity> findByCollegeCode(int collegeCode);
}
