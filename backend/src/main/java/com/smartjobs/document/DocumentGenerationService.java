package com.smartjobs.document;

import com.smartjobs.document.DocumentDraftClient.DraftJob;
import com.smartjobs.document.DocumentDraftClient.DraftProfile;
import com.smartjobs.document.DocumentDraftClient.DraftRequest;
import com.smartjobs.document.DocumentDraftClient.DraftResult;
import com.smartjobs.job.JobOffer;
import com.smartjobs.matching.MatchResponse;
import com.smartjobs.matching.MatchingService;
import com.smartjobs.matching.SkillNormalizer;
import com.smartjobs.profile.Profile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Writes a CV or cover-letter draft tailored to one job. The AI service writes it (with Bedrock
 * when configured); when the AI service can't be reached, a local template built from the same
 * facts is used. Drafts always start as DRAFT and need explicit approval.
 */
@Service
public class DocumentGenerationService {

    static final String BACKEND_TEMPLATE = "backend-template";
    private static final Logger log = LoggerFactory.getLogger(DocumentGenerationService.class);

    private final DocumentDraftClient client;
    private final MatchingService matching;

    public DocumentGenerationService(DocumentDraftClient client, MatchingService matching) {
        this.client = client;
        this.matching = matching;
    }

    public ApplicationDocument generate(Profile profile, JobOffer job, DocumentType type) {
        MatchResponse match = matching.match(profile, job);
        // Spell matched skills the way the job does ("postgres" -> "PostgreSQL") so writers don't list them twice.
        Map<String, String> jobSpelling = new HashMap<>();
        match.matchingSkills().forEach(skill -> jobSpelling.put(SkillNormalizer.key(skill), skill));
        List<String> skills = profile.getSkills().stream()
                .map(skill -> jobSpelling.getOrDefault(SkillNormalizer.key(skill), skill))
                .toList();
        DraftRequest request = new DraftRequest(
                type,
                new DraftProfile(profile.getFullName(), profile.getEmail(), profile.getPhone(),
                        profile.getProfessionalTitle(), profile.getEducation(), profile.getPreferredLocation(),
                        profile.getYearsOfExperience(), skills),
                new DraftJob(job.getTitle(), job.getCompany(), job.getLocation(), job.getEmploymentType(), job.getDescription()),
                match.matchingSkills(),
                match.missingSkills());

        try {
            DraftResult result = client.draft(request);
            String writer = result.model() == null ? result.provider() : result.provider() + " (" + result.model() + ")";
            return new ApplicationDocument(profile, job, type, result.content(), writer);
        } catch (RuntimeException e) {
            log.warn("AI service draft failed, using the local template: {}", e.getMessage());
            return new ApplicationDocument(profile, job, type, localDraft(request), BACKEND_TEMPLATE);
        }
    }

    /** Same honesty rules as the AI service: only profile facts, gaps marked with [brackets]. */
    static String localDraft(DraftRequest request) {
        DraftProfile p = request.profile();
        DraftJob j = request.job();
        String years = p.yearsOfExperience() == null ? null
                : p.yearsOfExperience() == 1 ? "1 year" : p.yearsOfExperience() + " years";

        if (request.type() == DocumentType.CV) {
            List<String> lines = new ArrayList<>();
            lines.add(p.fullName());
            if (present(p.professionalTitle())) lines.add(p.professionalTitle());
            String contact = joinPresent(" | ", p.email(), p.phone(), p.preferredLocation());
            if (!contact.isEmpty()) lines.add(contact);

            String summary = (present(p.professionalTitle()) ? p.professionalTitle() : "Candidate")
                    + (years == null ? "" : " with " + years + " of experience")
                    + ", applying for the " + j.title() + " role at " + j.company() + ".";
            if (!request.matchingSkills().isEmpty()) {
                summary += " Brings " + humanJoin(request.matchingSkills()) + ", which the role asks for.";
            }
            lines.add("");
            lines.add("Profile");
            lines.add(summary);

            Set<String> relevant = request.matchingSkills().stream()
                    .map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
            List<String> other = p.skills().stream()
                    .filter(s -> !relevant.contains(s.toLowerCase(Locale.ROOT))).toList();
            if (!request.matchingSkills().isEmpty()) {
                lines.add("");
                lines.add("Key skills for this role");
                lines.add(String.join(", ", request.matchingSkills()));
            }
            if (!other.isEmpty()) {
                lines.add("");
                lines.add(request.matchingSkills().isEmpty() ? "Skills" : "Other skills");
                lines.add(String.join(", ", other));
            }
            lines.add("");
            lines.add("Experience");
            lines.add("[Add each role: title, employer, dates, and one measurable result that relates to this job.]");
            lines.add("");
            lines.add("Education");
            lines.add(present(p.education()) ? p.education() : "[Add your degree, school and year.]");
            return String.join("\n", lines) + "\n";
        }

        String intro = "I'm applying for the " + j.title() + " position"
                + (present(j.location()) ? " (" + j.location() + ")." : ".");
        if (present(p.professionalTitle())) {
            intro += " I'm a " + p.professionalTitle() + (years == null ? "." : " with " + years + " of experience.");
        }
        String middle = request.matchingSkills().isEmpty()
                ? "[Explain in two sentences why your background suits this role.]"
                : "Your posting asks for " + humanJoin(request.matchingSkills()) + ", which I use in my work. "
                  + "[Add one concrete example: a project where you used them and what it achieved.]";
        List<String> letter = new ArrayList<>(List.of(
                "Dear " + j.company() + " hiring team,", "", intro, "", middle, "",
                "I'd welcome the chance to talk about how I can contribute to " + j.company() + ".", "",
                "Kind regards,", p.fullName()));
        if (present(p.email())) letter.add(p.email().trim());
        if (present(p.phone())) letter.add(p.phone().trim());
        return String.join("\n", letter) + "\n";
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    private static String joinPresent(String separator, String... values) {
        List<String> kept = new ArrayList<>();
        for (String value : values) {
            if (present(value)) kept.add(value.trim());
        }
        return String.join(separator, kept);
    }

    private static String humanJoin(List<String> items) {
        if (items.size() == 1) return items.get(0);
        return String.join(", ", items.subList(0, items.size() - 1)) + " and " + items.get(items.size() - 1);
    }
}
