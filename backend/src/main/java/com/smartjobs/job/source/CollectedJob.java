package com.smartjobs.job.source;

import java.util.List;

/** One real posting as returned by a job source, before it is stored. */
public record CollectedJob(
        String source,
        String title,
        String company,
        String location,
        String employmentType,
        String url,
        String description,
        List<String> tags
) {
    public CollectedJob {
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
