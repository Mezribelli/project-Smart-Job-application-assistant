import { useState } from "react";
import { API, apiRequest } from "../api";
import { Stamp } from "../components/Stamp";
import type { Application, AutomationPreview, Notify, Profile, SeleniumResult } from "../types";

type Props = {
  profile: Profile;
  applications: Application[];
  requireProfile: (action: string) => boolean;
  notify: Notify;
  onApplied: () => void;
};

const RESULT: Record<string, { title: string; stamp: string; toast: string }> = {
  SUBMITTED: { title: "Application submitted", stamp: "Submitted", toast: "Application submitted." },
  PREVIEW_FILLED: { title: "Form filled in, not submitted", stamp: "Prefilled", toast: "Form filled in. Nothing was submitted." },
  BROWSER_UNAVAILABLE: { title: "No browser available", stamp: "Not sent", toast: "No browser could be started. Nothing was submitted." },
  SUBMIT_NOT_FOUND: { title: "No submit button found", stamp: "Not sent", toast: "The form has no submit button. Nothing was submitted." },
  SUBMIT_UNCONFIRMED: { title: "Submission not confirmed", stamp: "Unconfirmed", toast: "The page didn't change after submitting. Check the site." },
  FAILED: { title: "The browser stopped", stamp: "Not sent", toast: "The browser stopped. Nothing was submitted." },
};

const fieldLabel = (name: string) => {
  const s = name.replace(/_/g, " ");
  return s.charAt(0).toUpperCase() + s.slice(1);
};

export function FormFill({ profile, applications, requireProfile, notify, onApplied }: Props) {
  const [url, setUrl] = useState("");
  const [applicationId, setApplicationId] = useState<number | "">("");
  const [preview, setPreview] = useState<AutomationPreview | null>(null);
  const [confirmed, setConfirmed] = useState(false);
  const [run, setRun] = useState<SeleniumResult | null>(null);
  const [busy, setBusy] = useState<"check" | "fill" | "submit" | null>(null);

  const check = async () => {
    if (!requireProfile("check an application form")) return;
    setBusy("check");
    try {
      const res = await apiRequest<AutomationPreview>(API, `/api/automation/preview?profileId=${profile.id}&url=${encodeURIComponent(url)}`, {
        method: "POST",
      });
      setPreview(res);
      setRun(null);
      setConfirmed(false);
      const manual = res.fields.filter((f) => !f.supported).length;
      notify.ok(manual ? `Form checked. ${manual === 1 ? "1 field needs" : `${manual} fields need`} you.` : "Form checked. Every field can be filled for you.");
    } catch (err) {
      notify.fail(err, "Couldn't check the form at that address.");
    } finally {
      setBusy(null);
    }
  };

  const browser = async (submit: boolean) => {
    if (!requireProfile("fill application forms")) return;
    if (applicationId === "") {
      notify.fail(null, "Choose the application this form is for.");
      return;
    }
    if (submit && !window.confirm(`Fill in and submit the form at ${url}? Your details will be sent to that site.`)) return;
    setBusy(submit ? "submit" : "fill");
    try {
      const res = await apiRequest<SeleniumResult>(
        API,
        `/api/automation/selenium-apply?applicationId=${applicationId}&url=${encodeURIComponent(url)}&confirm=${submit}`,
        { method: "POST" },
      );
      setRun(res);
      const message = RESULT[res.status]?.toast ?? "Nothing was submitted.";
      if (res.submitted || res.status === "PREVIEW_FILLED") notify.ok(message);
      else notify.fail(null, message);
      if (res.submitted) onApplied();
    } catch (err) {
      notify.fail(err, "The browser couldn't fill the form.");
    } finally {
      setBusy(null);
    }
  };


  return (
    <section aria-labelledby="fill-title">
      <div className="sheet-head">
        <div>
          <h1 id="fill-title">Form filling</h1>
          <p className="lede">
            Choose an application and give the address of its form. The assistant opens it in a browser, fills in your name, email and
            phone, adds the cover letter and CV you approved for that job, and only submits when you say so.
          </p>
        </div>
      </div>

      <div className="url-bar">
        <label className="field">
          <span>Application</span>
          <select
            id="input-automation-application"
            value={applicationId}
            onChange={(e) => setApplicationId(e.target.value ? Number(e.target.value) : "")}
          >
            <option value="">{applications.length ? "Choose an application" : "Track an application first"}</option>
            {applications.map((app) => (
              <option key={app.id} value={app.id}>
                {app.job.title}, {app.job.company}
              </option>
            ))}
          </select>
        </label>
        <label className="field">
          <span>Application form address</span>
          <input id="input-automation-url" type="url" value={url} onChange={(e) => setUrl(e.target.value)} placeholder="https://" />
        </label>
        <div className="actions">
          <button type="button" className="btn" disabled={busy !== null} onClick={() => void check()}>
            {busy === "check" ? "Checking…" : "Check fields"}
          </button>
          <button type="button" className="btn btn-ink" disabled={busy !== null} onClick={() => void browser(false)}>
            {busy === "fill" ? "Filling in…" : "Fill in without submitting"}
          </button>
          <button type="button" className="btn btn-danger" disabled={busy !== null} onClick={() => void browser(true)}>
            {busy === "submit" ? "Submitting…" : "Fill in and submit"}
          </button>
        </div>
      </div>

      {preview && !run && (
        <div className="carbon">
          <h2>What will go into the form</h2>
          <p className="meta">{preview.url}</p>
          <dl className="carbon-fields">
            {preview.fields.map((f) => (
              <div className={`carbon-row ${f.supported ? "" : "needs-you"}`} key={f.fieldName}>
                <dt>{fieldLabel(f.fieldName)}</dt>
                <dd className="typed-value">{f.value || "empty"}</dd>
                <dd className="carbon-state">{f.supported ? "Filled for you" : "Needs you"}</dd>
              </div>
            ))}
          </dl>
          <label className="check">
            <input id="confirm-submit-checkbox" type="checkbox" checked={confirmed} onChange={(e) => setConfirmed(e.target.checked)} />
            <span>I've checked every field, including the ones marked “Needs you”, and want to submit.</span>
          </label>
          <button type="button" className="btn btn-ink" disabled={!confirmed || busy !== null} onClick={() => void browser(true)}>
            {busy === "submit" ? "Submitting…" : "Submit application"}
          </button>
        </div>
      )}

      {run && (
        <div className="carbon">
          <div className="paper-head">
            <div>
              <h2>{RESULT[run.status]?.title ?? "Not submitted"}</h2>
              <p className="meta">{run.url}</p>
            </div>
            <Stamp label={RESULT[run.status]?.stamp ?? "Not sent"} fresh />
          </div>
          {run.fieldsFilled.length > 0 && (
            <p className="skill-sum">
              <span className="skill-sum-label">Filled</span>
              {run.fieldsFilled.map((f) => (
                <span key={f} className="skill skill-have">
                  {f}
                </span>
              ))}
            </p>
          )}
          <h3 className="log-title">Browser log, status {run.status.toLowerCase()}</h3>
          <ol className="log">
            {run.executionLogs.map((line, i) => (
              <li key={i}>{line}</li>
            ))}
          </ol>
        </div>
      )}
    </section>
  );
}
