package com.smartjobs.support;

import com.smartjobs.job.source.CollectedJob;
import com.smartjobs.job.source.JobQuery;
import com.smartjobs.job.source.JobSource;
import java.util.ArrayList;
import java.util.List;

/** In-memory job board for tests: returns the postings it was given, or fails on demand. */
public class FakeJobSource implements JobSource {

    private final String name;
    private List<CollectedJob> jobs = List.of();
    private RuntimeException failure;
    private final List<JobQuery> queries = new ArrayList<>();

    public FakeJobSource(String name) {
        this.name = name;
    }

    public void willReturn(CollectedJob... postings) {
        this.jobs = List.of(postings);
        this.failure = null;
    }

    public void willFail(String reason) {
        this.failure = new IllegalStateException(reason);
    }

    public void reset() {
        jobs = List.of();
        failure = null;
        queries.clear();
    }

    public List<JobQuery> queries() {
        return queries;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public List<CollectedJob> search(JobQuery query) {
        queries.add(query);
        if (failure != null) {
            throw failure;
        }
        return jobs;
    }
}
