package com.smartjobs.application;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.smartjobs.document.ApplicationDocument;
import com.smartjobs.job.JobOffer;
import com.smartjobs.profile.Profile;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Entity
@Table(name = "job_applications")
public class JobApplication {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    private Profile profile;
    @ManyToOne(optional = false)
    private JobOffer job;
    @Enumerated(EnumType.STRING)
    private ApplicationStatus status = ApplicationStatus.DRAFT;
    @Column(columnDefinition = "TEXT")
    private String notes;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();
    /** When the assistant submitted the application form. Null until a real submission. */
    private Instant appliedAt;

    /** Documents that went out with the submission. Served by GET /api/applications/{id}/documents. */
    @JsonIgnore
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "application_sent_documents",
            joinColumns = @JoinColumn(name = "application_id"),
            inverseJoinColumns = @JoinColumn(name = "document_id"))
    private List<ApplicationDocument> sentDocuments = new ArrayList<>();

    protected JobApplication() {}
    public JobApplication(Profile profile, JobOffer job, String notes) {
        this.profile = profile; this.job = job; this.notes = notes;
    }
    public Long getId() { return id; }
    public Profile getProfile() { return profile; }
    public JobOffer getJob() { return job; }
    public ApplicationStatus getStatus() { return status; }
    public String getNotes() { return notes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getAppliedAt() { return appliedAt; }
    public List<ApplicationDocument> getSentDocuments() { return List.copyOf(sentDocuments); }

    /** Records a real submission and the documents that were sent with it. */
    public void markApplied(Collection<ApplicationDocument> documents) {
        Instant now = Instant.now();
        this.status = ApplicationStatus.APPLIED;
        this.appliedAt = now;
        this.updatedAt = now;
        for (ApplicationDocument document : documents) {
            if (!sentDocuments.contains(document)) {
                sentDocuments.add(document);
            }
        }
    }
    public void update(ApplicationStatus status, String notes) {
        if (status != null) {
            this.status = status;
        }
        if (notes != null) {
            this.notes = notes;
        }
        this.updatedAt = Instant.now();
    }
}
