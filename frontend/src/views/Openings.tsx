import { FormEvent, useMemo, useState } from "react";
import { API, apiRequest, splitList } from "../api";
import type { Application, DocumentItem, Job, MatchResult, Notify, Profile } from "../types";

const emptyDraft = {
  title: "",
  company: "",
  location: "",
  employmentType: "Full-time",
  description: "",
  skills: "",
  minimumExperienceYears: 2,
};

type Props = {
  profile: Profile;
  jobs: Job[];
  matches: Record<number, MatchResult>;
  keyword: string;
  setKeyword: (value: string) => void;
  loadJobs: (search?: string, current?: Profile) => Promise<void>;
  requireProfile: (action: string) => boolean;
  onApplicationTracked: () => Promise<void>;
  onDocumentCreated: (doc: DocumentItem) => Promise<void>;
  notify: Notify;
};

const fitTone = (score: number) => (score >= 70 ? "fit-strong" : score >= 40 ? "fit-fair" : "fit-weak");

export function Openings(props: Props) {
  const { profile, jobs, matches, keyword, setKeyword, loadJobs, requireProfile, notify } = props;
  const [draft, setDraft] = useState(emptyDraft);
  const [adding, setAdding] = useState(false);
  const [collecting, setCollecting] = useState(false);
  const [busyJob, setBusyJob] = useState<number | null>(null);

  const sorted = useMemo(
    () => [...jobs].sort((a, b) => (matches[b.id]?.score ?? -1) - (matches[a.id]?.score ?? -1)),
    [jobs, matches],
  );
  const strongFits = jobs.filter((j) => (matches[j.id]?.score ?? 0) >= 70).length;
  const scored = Object.keys(matches).length > 0;

  const saveJob = async (e: FormEvent) => {
    e.preventDefault();
    try {
      await apiRequest<Job>(API, "/api/jobs", {
        method: "POST",
        body: JSON.stringify({ ...draft, skills: splitList(draft.skills) }),
      });
      setDraft(emptyDraft);
      setAdding(false);
      notify.ok(`Added ${draft.title} at ${draft.company}.`);
      await loadJobs();
    } catch (err) {
      notify.fail(err, "Couldn't add the opening.");
    }
  };

  const collect = async () => {
    if (!requireProfile("find openings that match it")) return;
    setCollecting(true);
    try {
      const res = await apiRequest<{ totalFound: number; newlyAdded: number }>(
        API,
        `/api/jobs/collect-matching?profileId=${profile.id}`,
        { method: "POST" },
      );
      notify.ok(
        res.newlyAdded > 0
          ? `Found ${res.totalFound} matching openings. ${res.newlyAdded} are new.`
          : `Found ${res.totalFound} matching openings, all already on your list.`,
      );
      await loadJobs(keyword, profile);
    } catch (err) {
      notify.fail(err, "Couldn't search for matching openings.");
    } finally {
      setCollecting(false);
    }
  };

  const track = async (job: Job) => {
    if (!requireProfile("track applications")) return;
    setBusyJob(job.id);
    try {
      await apiRequest<Application>(API, `/api/applications?profileId=${profile.id}&jobId=${job.id}`, { method: "POST" });
      notify.ok(`Tracking ${job.title}. It's on the Applications board as a draft.`);
      await props.onApplicationTracked();
    } catch (err) {
      notify.fail(err, "Couldn't track this application.");
    } finally {
      setBusyJob(null);
    }
  };

  const generate = async (job: Job, type: "CV" | "COVER_LETTER") => {
    if (!requireProfile("draft documents")) return;
    setBusyJob(job.id);
    try {
      const doc = await apiRequest<DocumentItem>(
        API,
        `/api/documents/generate?profileId=${profile.id}&jobId=${job.id}&type=${type}`,
        { method: "POST" },
      );
      notify.ok(`${type === "CV" ? "CV" : "Cover letter"} drafted for ${job.company}. Review it before you approve it.`);
      await props.onDocumentCreated(doc);
    } catch (err) {
      notify.fail(err, "Couldn't draft the document.");
    } finally {
      setBusyJob(null);
    }
  };

  const remove = async (job: Job) => {
    if (!window.confirm(`Delete ${job.title} at ${job.company}? This can't be undone.`)) return;
    try {
      await apiRequest(API, `/api/jobs/${job.id}`, { method: "DELETE" });
      notify.ok(`Deleted ${job.title}.`);
      await loadJobs();
    } catch (err) {
      notify.fail(err, "Couldn't delete the opening.");
    }
  };

  return (
    <section aria-labelledby="openings-title">
      <div className="sheet-head">
        <div>
          <h1 id="openings-title">Openings</h1>
          <p className="lede">
            {jobs.length === 0
              ? "Nothing on your list yet."
              : scored
                ? `${jobs.length} on your list, ${strongFits} fit your skills at 70% or more. Best fits first.`
                : `${jobs.length} on your list. Save your profile to see how well each one fits.`}
          </p>
        </div>
        <div className="actions">
          <button type="button" id="btn-auto-collect-jobs" className="btn" disabled={collecting} onClick={() => void collect()}>
            {collecting ? "Searching…" : "Find matching openings"}
          </button>
          <button
            type="button"
            id="btn-add-job-toggle"
            className="btn btn-ink"
            aria-expanded={adding}
            onClick={() => setAdding(!adding)}
          >
            {adding ? "Close form" : "Add an opening"}
          </button>
        </div>
      </div>

      {adding && (
        <form className="inset-form" onSubmit={saveJob}>
          <h2>New opening</h2>
          <div className="field-grid">
            <label className="field">
              <span>Job title</span>
              <input required placeholder="Senior backend engineer" value={draft.title} onChange={(e) => setDraft({ ...draft, title: e.target.value })} />
            </label>
            <label className="field">
              <span>Company</span>
              <input required placeholder="Company name" value={draft.company} onChange={(e) => setDraft({ ...draft, company: e.target.value })} />
            </label>
            <label className="field">
              <span>Location</span>
              <input placeholder="Remote, or a city" value={draft.location} onChange={(e) => setDraft({ ...draft, location: e.target.value })} />
            </label>
            <label className="field">
              <span>Employment type</span>
              <input value={draft.employmentType} onChange={(e) => setDraft({ ...draft, employmentType: e.target.value })} />
            </label>
          </div>
          <label className="field">
            <span>Required skills, separated by commas</span>
            <input placeholder="Java, Spring Boot, PostgreSQL, Docker" value={draft.skills} onChange={(e) => setDraft({ ...draft, skills: e.target.value })} />
          </label>
          <label className="field">
            <span>Description</span>
            <textarea rows={5} placeholder="Paste the job description" value={draft.description} onChange={(e) => setDraft({ ...draft, description: e.target.value })} />
          </label>
          <button type="submit" className="btn btn-ink">
            Save opening
          </button>
        </form>
      )}

      <form
        className="search"
        role="search"
        onSubmit={(e) => {
          e.preventDefault();
          void loadJobs(keyword);
        }}
      >
        <label className="visually-hidden" htmlFor="input-search-jobs">
          Search openings
        </label>
        <input
          id="input-search-jobs"
          type="search"
          placeholder="Search by title, company or keyword"
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
        />
        <button type="submit" className="btn">
          Search
        </button>
        {keyword && (
          <button
            type="button"
            className="btn btn-plain"
            onClick={() => {
              setKeyword("");
              void loadJobs("");
            }}
          >
            Clear
          </button>
        )}
      </form>

      {jobs.length === 0 ? (
        <div className="empty">
          <p>{keyword ? `No openings match “${keyword}”.` : "Add an opening you found, or let the assistant find ones that match your profile."}</p>
        </div>
      ) : (
        <ol className="ledger">
          <li className="ledger-key" aria-hidden="true">
            <span>Fit</span>
            <span>Opening</span>
          </li>
          {sorted.map((job) => {
            const match = matches[job.id];
            const meta = [job.company, job.location || "Location not given", job.employmentType].filter(Boolean).join(", ");
            return (
              <li className="ledger-row" key={job.id}>
                <div className={`fit ${match ? fitTone(match.score) : "fit-none"}`}>
                  {match ? (
                    <>
                      <span className="fit-num">{match.score}</span>
                      <span className="fit-unit">%</span>
                    </>
                  ) : (
                    <span className="fit-num" title="Save your profile to score this opening">
                      –
                    </span>
                  )}
                </div>

                <article className="row-body">
                  <header className="row-head">
                    <div>
                      <h3>{job.title}</h3>
                      <p className="meta">{meta}</p>
                    </div>
                    {job.status && <span className="tag">{job.status.replace(/_/g, " ").toLowerCase()}</span>}
                  </header>

                  {job.description && (
                    <p className="desc">{job.description.length > 240 ? `${job.description.slice(0, 240).trimEnd()}…` : job.description}</p>
                  )}

                  {match ? (
                    <div className="skill-sum">
                      {match.matchingSkills.length > 0 && (
                        <p>
                          <span className="skill-sum-label">You have</span>
                          {match.matchingSkills.map((s) => (
                            <span key={s} className="skill skill-have">
                              {s}
                            </span>
                          ))}
                        </p>
                      )}
                      {match.missingSkills.length > 0 && (
                        <p>
                          <span className="skill-sum-label">Missing</span>
                          {match.missingSkills.map((s) => (
                            <span key={s} className="skill skill-miss">
                              {s}
                            </span>
                          ))}
                        </p>
                      )}
                      {match.recommendation && <p className="advice">{match.recommendation}</p>}
                    </div>
                  ) : (
                    job.skills.length > 0 && (
                      <p className="skill-sum">
                        {job.skills.map((s) => (
                          <span key={s} className="skill">
                            {s}
                          </span>
                        ))}
                      </p>
                    )
                  )}

                  <div className="row-actions">
                    <button type="button" className="btn btn-ink btn-sm" disabled={busyJob === job.id} onClick={() => void track(job)}>
                      Track application
                    </button>
                    <button type="button" className="btn btn-sm" disabled={busyJob === job.id} onClick={() => void generate(job, "CV")}>
                      Draft CV
                    </button>
                    <button type="button" className="btn btn-sm" disabled={busyJob === job.id} onClick={() => void generate(job, "COVER_LETTER")}>
                      Draft cover letter
                    </button>
                    <button type="button" className="btn btn-plain btn-danger btn-sm push-right" onClick={() => void remove(job)}>
                      Delete
                    </button>
                  </div>
                </article>
              </li>
            );
          })}
        </ol>
      )}
    </section>
  );
}
