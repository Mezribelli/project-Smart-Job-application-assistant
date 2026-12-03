package com.smartjobs.document;

import java.util.List;

/** Asks the AI service to write a CV or cover-letter draft. */
public interface DocumentDraftClient {

    /** @throws RuntimeException when the AI service can't be reached or returns an unusable answer */
    DraftResult draft(DraftRequest request);

    record DraftRequest(
            DocumentType type,
            DraftProfile profile,
            DraftJob job,
            List<String> matchingSkills,
            List<String> missingSkills
    ) {}

    record DraftProfile(
            String fullName,
            String email,
            String phone,
            String professionalTitle,
            String education,
            String preferredLocation,
            Integer yearsOfExperience,
            List<String> skills
    ) {}

    record DraftJob(String title, String company, String location, String employmentType, String description) {}

    record DraftResult(String content, String provider, String model, boolean fallback, List<String> notes) {}
}
