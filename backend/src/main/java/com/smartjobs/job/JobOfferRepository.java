package com.smartjobs.job;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JobOfferRepository extends JpaRepository<JobOffer, Long> {
    List<JobOffer> findByTitleContainingIgnoreCaseOrCompanyContainingIgnoreCaseOrDescriptionContainingIgnoreCase(
            String title, String company, String description);

    /** Returns which of the given posting URLs are already stored, in one query. */
    @Query("select j.url from JobOffer j where j.url in :urls")
    Set<String> findExistingUrls(@Param("urls") Collection<String> urls);
}
