package com.smartjobs.application;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationRepository extends JpaRepository<JobApplication, Long> {
    List<JobApplication> findByProfileId(Long profileId);

    Optional<JobApplication> findFirstByProfileIdAndJobIdOrderByCreatedAtDesc(Long profileId, Long jobId);
}
