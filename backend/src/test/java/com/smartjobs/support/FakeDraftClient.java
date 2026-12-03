package com.smartjobs.support;

import com.smartjobs.document.DocumentDraftClient;
import java.util.ArrayList;
import java.util.List;

/** Stands in for the AI service. Unreachable by default, so tests exercise the local template. */
public class FakeDraftClient implements DocumentDraftClient {

    private DraftResult reply;
    private final List<DraftRequest> requests = new ArrayList<>();

    public void willReply(DraftResult result) {
        this.reply = result;
    }

    public void reset() {
        reply = null;
        requests.clear();
    }

    public List<DraftRequest> requests() {
        return requests;
    }

    @Override
    public DraftResult draft(DraftRequest request) {
        requests.add(request);
        if (reply == null) {
            throw new IllegalStateException("I/O error on POST request: Connection refused");
        }
        return reply;
    }
}
