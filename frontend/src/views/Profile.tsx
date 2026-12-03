import { FormEvent, useEffect, useState } from "react";
import { API, apiRequest, splitList } from "../api";
import type { Notify, Profile } from "../types";

const EMPLOYMENT_TYPES = ["FULL_TIME", "PART_TIME", "CONTRACT", "INTERNSHIP"];

type Props = {
  profile: Profile;
  onSaved: (saved: Profile) => Promise<void>;
  notify: Notify;
};

export function ProfileView({ profile, onSaved, notify }: Props) {
  const [form, setForm] = useState<Profile>(profile);
  const [skillsText, setSkillsText] = useState(profile.skills.join(", "));
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    setForm(profile);
    setSkillsText(profile.skills.join(", "));
  }, [profile]);

  const skills = splitList(skillsText);

  const save = async (e: FormEvent) => {
    e.preventDefault();
    setSaving(true);
    const body = JSON.stringify({ ...form, skills });
    try {
      const saved = form.id
        ? await apiRequest<Profile>(API, `/api/profiles/${form.id}`, { method: "PUT", body })
        : await apiRequest<Profile>(API, "/api/profiles", { method: "POST", body });
      notify.ok(form.id ? "Profile saved. Fit scores are updated." : "Profile saved. Openings are now scored against your skills.");
      await onSaved(saved);
    } catch (err) {
      notify.fail(err, "Couldn't save your profile.");
    } finally {
      setSaving(false);
    }
  };

  const set = (key: keyof Profile) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setForm({ ...form, [key]: e.target.value });

  return (
    <section aria-labelledby="profile-title">
      <div className="sheet-head">
        <div>
          <h1 id="profile-title">Profile</h1>
          <p className="lede">Your details fill in application forms and your skills score every opening. Keep them current.</p>
        </div>
      </div>

      <form className="profile-form" onSubmit={save}>
        <fieldset>
          <legend>Contact</legend>
          <div className="field-grid">
            <label className="field">
              <span>Full name</span>
              <input required autoComplete="name" value={form.fullName} onChange={set("fullName")} />
            </label>
            <label className="field">
              <span>Email</span>
              <input required type="email" autoComplete="email" value={form.email} onChange={set("email")} />
            </label>
            <label className="field">
              <span>Phone</span>
              <input type="tel" autoComplete="tel" value={form.phone || ""} onChange={set("phone")} />
            </label>
            <label className="field">
              <span>Preferred location</span>
              <input placeholder="Remote, or a city" value={form.preferredLocation || ""} onChange={set("preferredLocation")} />
            </label>
          </div>
        </fieldset>

        <fieldset>
          <legend>Experience</legend>
          <div className="field-grid">
            <label className="field">
              <span>Professional title</span>
              <input placeholder="Full-stack engineer" value={form.professionalTitle || ""} onChange={set("professionalTitle")} />
            </label>
            <label className="field">
              <span>Years of experience</span>
              <input
                type="number"
                min={0}
                max={50}
                value={form.yearsOfExperience ?? 0}
                onChange={(e) => setForm({ ...form, yearsOfExperience: parseInt(e.target.value, 10) || 0 })}
              />
            </label>
            <label className="field">
              <span>Education</span>
              <input placeholder="Degree, school" value={form.education || ""} onChange={set("education")} />
            </label>
            <label className="field">
              <span>Looking for</span>
              <select value={form.desiredEmploymentType || "FULL_TIME"} onChange={set("desiredEmploymentType")}>
                <option value="FULL_TIME">Full-time</option>
                <option value="PART_TIME">Part-time</option>
                <option value="CONTRACT">Contract</option>
                <option value="INTERNSHIP">Internship</option>
                {form.desiredEmploymentType && !EMPLOYMENT_TYPES.includes(form.desiredEmploymentType) && (
                  <option value={form.desiredEmploymentType}>{form.desiredEmploymentType}</option>
                )}
              </select>
            </label>
          </div>
        </fieldset>

        <fieldset>
          <legend>Skills</legend>
          <label className="field">
            <span>Separate skills with commas</span>
            <input placeholder="Python, Java, React, Docker, SQL" value={skillsText} onChange={(e) => setSkillsText(e.target.value)} />
          </label>
          {skills.length > 0 && (
            <p className="skill-sum" aria-label="Skills that will be saved">
              {skills.map((s) => (
                <span key={s} className="skill skill-have">
                  {s}
                </span>
              ))}
            </p>
          )}
        </fieldset>

        <button type="submit" className="btn btn-ink" disabled={saving}>
          {saving ? "Saving…" : "Save profile"}
        </button>
      </form>
    </section>
  );
}
