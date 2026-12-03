package com.smartjobs.document;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentRepository extends JpaRepository<ApplicationDocument, Long> {
    List<ApplicationDocument> findByProfileId(Long profileId);

    Optional<ApplicationDocument> findFirstByProfileIdAndJobIdAndTypeAndStatusOrderByCreatedAtDesc(
            Long profileId, Long jobId, DocumentType type, DocumentStatus status);
}
