import { useState } from "react";
import { API, apiRequest } from "../api";
import type { Application, ApplicationStatus, Dashboard, Notify } from "../types";

const STAGES: { id: ApplicationStatus; label: string }[] = [
  { id: "DRAFT", label: "Draft" },
  { id: "APPLIED", label: "Applied" },
  { id: "INTERVIEWING", label: "Interviewing" },
  { id: "OFFERED", label: "Offered" },
  { id: "REJECTED", label: "Rejected" },
];

type Props = {
  applications: Application[];
  dashboard: Dashboard | null;
  reload: () => Promise<void>;
  goToOpenings: () => void;
  notify: Notify;
};

export function Applications({ applications, dashboard, reload, goToOpenings, notify }: Props) {
  const [noteFor, setNoteFor] = useState<number | null>(null);
  const [noteText, setNoteText] = useState("");

  const patch = async (app: Application, body: { status?: ApplicationStatus; notes?: string }, done: string) => {
    try {
      await apiRequest<Application>(API, `/api/applications/${app.id}`, { method: "PATCH", body: JSON.stringify(body) });
      notify.ok(done);
      await reload();
    } catch (err) {
      notify.fail(err, "Couldn't update the application.");
    }
  };

  const total = dashboard?.total ?? applications.length;
  const active = applications.filter((a) => a.status === "APPLIED" || a.status === "INTERVIEWING").length;

  return (
    <section aria-labelledby="apps-title">
      <div className="sheet-head">
        <div>
          <h1 id="apps-title">Applications</h1>
          <p className="lede">
            {total === 0
              ? "Track an opening to follow it from draft to offer."
              : `${total} tracked, ${active} waiting to hear back. Move a card when something changes.`}
          </p>
        </div>
      </div>

      {applications.length === 0 ? (
        <div className="empty">
          <p>No applications yet. Choose Track application on any opening.</p>
          <button type="button" className="btn btn-ink" onClick={goToOpenings}>
            Go to openings
          </button>
        </div>
      ) : (
        <div className="board">
          {STAGES.map((stage) => {
            const items = applications.filter((a) => a.status === stage.id);
            const count = dashboard?.byStatus?.[stage.id] ?? items.length;
            return (
              <section className={`lane lane-${stage.id.toLowerCase()}`} key={stage.id} aria-label={`${stage.label}, ${count}`}>
                <h2 className="lane-head">
                  {stage.label}
                  <span className="lane-count">{count}</span>
                </h2>
                {items.length === 0 && <p className="lane-empty">None</p>}
                {items.map((app) => (
                  <article className="index-card" key={app.id}>
                    <div className="index-card-head">
                      <h3>{app.job.title}</h3>
                    </div>
                    <p className="meta">
                      {app.job.company}, {app.job.location || "location not given"}
                    </p>

                    {noteFor === app.id ? (
                      <div className="note-edit">
                        <label className="visually-hidden" htmlFor={`note-${app.id}`}>
                          Note for {app.job.title}
                        </label>
                        <textarea id={`note-${app.id}`} rows={3} value={noteText} onChange={(e) => setNoteText(e.target.value)} />
                        <div className="row-actions">
                          <button
                            type="button"
                            className="btn btn-ink btn-sm"
                            onClick={() => {
                              setNoteFor(null);
                              void patch(app, { notes: noteText }, "Note saved.");
                            }}
                          >
                            Save note
                          </button>
                          <button type="button" className="btn btn-plain btn-sm" onClick={() => setNoteFor(null)}>
                            Cancel
                          </button>
                        </div>
                      </div>
                    ) : (
                      <button
                        type="button"
                        className={`note ${app.notes ? "" : "note-empty"}`}
                        onClick={() => {
                          setNoteFor(app.id);
                          setNoteText(app.notes ?? "");
                        }}
                      >
                        {app.notes || "Add a note"}
                      </button>
                    )}

                    <label className="move">
                      <span>Move to</span>
                      <select
                        value={app.status}
                        onChange={(e) => {
                          const next = e.target.value as ApplicationStatus;
                          const label = STAGES.find((s) => s.id === next)?.label ?? next;
                          void patch(app, { status: next }, `${app.job.title} moved to ${label}.`);
                        }}
                      >
                        {STAGES.map((s) => (
                          <option key={s.id} value={s.id}>
                            {s.label}
                          </option>
                        ))}
                      </select>
                    </label>
                  </article>
                ))}
              </section>
            );
          })}
        </div>
      )}
    </section>
  );
}
