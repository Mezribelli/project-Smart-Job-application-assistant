package com.smartjobs.job.source;

import java.util.List;

/** An external job board the collector can search. Implementations must never invent postings. */
public interface JobSource {

    /** Human-readable name, stored on each collected offer and used in error messages. */
    String name();

    /**
     * Searches the board. Throws when the board can't be reached or answers with something unusable,
     * so the collector can report the failure instead of returning a silently empty list.
     */
    List<CollectedJob> search(JobQuery query);
}
