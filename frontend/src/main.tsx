import { useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import "./styles.css";
import { AI_API, API, apiRequest, errorText } from "./api";
import { StampFilter } from "./components/Stamp";
import type { Application, Dashboard, DocumentItem, Job, MatchResult, Notify, Profile } from "./types";
import { Openings } from "./views/Openings";
import { Documents } from "./views/Documents";
import { Applications } from "./views/Applications";
import { FormFill } from "./views/FormFill";
import { CodeTests } from "./views/CodeTests";
import { ProfileView } from "./views/Profile";

export type Tab = "jobs" | "docs" | "apps" | "automation" | "code" | "profile";

const emptyProfile: Profile = {
  fullName: "",
  email: "",
  phone: "",
  professionalTitle: "",
  preferredLocation: "",
  education: "",
  desiredEmploymentType: "FULL_TIME",
  yearsOfExperience: 3,
  skills: [],
};

type Toast = { kind: "ok" | "fail"; text: string } | null;

function App() {
  const [tab, setTab] = useState<Tab>("jobs");
  const [profile, setProfile] = useState<Profile>(emptyProfile);
  const [jobs, setJobs] = useState<Job[]>([]);
  const [matches, setMatches] = useState<Record<number, MatchResult>>({});
  const [keyword, setKeyword] = useState("");
  const [documents, setDocuments] = useState<DocumentItem[]>([]);
  const [openDocId, setOpenDocId] = useState<number | null>(null);
  const [applications, setApplications] = useState<Application[]>([]);
  const [dashboard, setDashboard] = useState<Dashboard | null>(null);
  const [backendUp, setBackendUp] = useState<boolean | null>(null);
  const [aiUp, setAiUp] = useState<boolean | null>(null);
  const [toast, setToast] = useState<Toast>(null);

  const notify: Notify = {
    ok: (text) => setToast({ kind: "ok", text }),
    fail: (err, fallback) => setToast({ kind: "fail", text: errorText(err, fallback) }),
  };

  useEffect(() => {
    if (toast?.kind !== "ok") return;
    const timer = window.setTimeout(() => setToast(null), 5000);
    return () => window.clearTimeout(timer);
  }, [toast]);

  const loadJobs = async (search = keyword, current = profile) => {
    try {
      const list = await apiRequest<Job[]>(API, `/api/jobs${search ? `?keyword=${encodeURIComponent(search)}` : ""}`);
      setJobs(list);
      if (current.id && list.length > 0) {
        const map: Record<number, MatchResult> = {};
        await Promise.all(
          list.map(async (j) => {
            try {
              map[j.id] = await apiRequest<MatchResult>(API, `/api/matching/profiles/${current.id}/jobs/${j.id}`);
            } catch {
              // a missing score leaves the row unscored
            }
          }),
        );
        setMatches(map);
      }
    } catch (err) {
      notify.fail(err, "Couldn't load openings. Check that the API is running on port 8080.");
    }
  };

  const loadDocuments = async (profileId = profile.id) => {
    if (!profileId) return;
    try {
      setDocuments(await apiRequest<DocumentItem[]>(API, `/api/documents?profileId=${profileId}`));
    } catch {
      // documents are optional on first load
    }
  };

  const loadApplications = async (profileId = profile.id) => {
    if (!profileId) return;
    try {
      const [apps, dash] = await Promise.all([
        apiRequest<Application[]>(API, `/api/applications?profileId=${profileId}`),
        apiRequest<Dashboard>(API, `/api/applications/dashboard?profileId=${profileId}`),
      ]);
      setApplications(apps);
      setDashboard(dash);
    } catch {
      // applications are optional on first load
    }
  };

  useEffect(() => {
    apiRequest(API, "/api/health").then(() => setBackendUp(true), () => setBackendUp(false));
    apiRequest(AI_API, "/health").then(() => setAiUp(true), () => setAiUp(false));
    apiRequest<Profile[]>(API, "/api/profiles")
      .then(async (profiles) => {
        const first = profiles[0];
        if (first) {
          setProfile(first);
          await Promise.all([loadJobs("", first), loadDocuments(first.id), loadApplications(first.id)]);
        } else {
          await loadJobs("", emptyProfile);
        }
      })
      .catch(() => void loadJobs("", emptyProfile));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const requireProfile = (action: string) => {
    if (profile.id) return true;
    setToast({ kind: "fail", text: `Save your profile first, then ${action}.` });
    setTab("profile");
    return false;
  };

  const onProfileSaved = async (saved: Profile) => {
    setProfile(saved);
    await Promise.all([loadJobs(keyword, saved), loadDocuments(saved.id), loadApplications(saved.id)]);
  };

  const onDocumentCreated = async (doc: DocumentItem) => {
    await loadDocuments();
    setOpenDocId(doc.id);
    setTab("docs");
  };

  const tabs: { id: Tab; label: string; count?: number }[] = [
    { id: "jobs", label: "Openings", count: jobs.length },
    { id: "docs", label: "Documents", count: documents.length },
    { id: "apps", label: "Applications", count: applications.length },
    { id: "automation", label: "Form filling" },
    { id: "code", label: "Code tests" },
    { id: "profile", label: "Profile" },
  ];

  const serviceText = (up: boolean | null) => (up === null ? "checking" : up ? "online" : "offline");

  return (
    <div className="desk">
      <StampFilter />
      <a className="skip-link" href="#sheet">
        Skip to content
      </a>

      <header className="masthead">
        <div className="wordmark">
          <span className="wordmark-name">Smart Job Assistant</span>
          <span className="wordmark-line">Find the role, tailor the papers, send it off.</span>
        </div>

        <div className="masthead-side">
          <button type="button" className="candidate" onClick={() => setTab("profile")}>
            {profile.fullName ? (
              <>
                <span className="candidate-name">{profile.fullName}</span>
                <span className="candidate-title">{profile.professionalTitle || "Add your title"}</span>
              </>
            ) : (
              <span className="candidate-name">Set up your profile</span>
            )}
          </button>
          <p className="services" aria-live="polite">
            <span className={`dot ${backendUp ? "dot-up" : backendUp === false ? "dot-down" : ""}`} />
            API {serviceText(backendUp)}
            <span className={`dot ${aiUp ? "dot-up" : aiUp === false ? "dot-down" : ""}`} />
            AI service {serviceText(aiUp)}
          </p>
        </div>
      </header>

      <nav className="folder-tabs" aria-label="Sections">
        {tabs.map((t) => (
          <button
            key={t.id}
            type="button"
            id={`tab-${t.id}`}
            className="folder-tab"
            aria-current={tab === t.id ? "page" : undefined}
            onClick={() => setTab(t.id)}
          >
            {t.label}
            {t.count !== undefined && t.count > 0 && <span className="tab-count">{t.count}</span>}
          </button>
        ))}
      </nav>

      <main className="sheet" id="sheet" tabIndex={-1}>
        {tab === "jobs" && (
          <Openings
            profile={profile}
            jobs={jobs}
            matches={matches}
            keyword={keyword}
            setKeyword={setKeyword}
            loadJobs={loadJobs}
            requireProfile={requireProfile}
            onApplicationTracked={() => loadApplications()}
            onDocumentCreated={onDocumentCreated}
            notify={notify}
          />
        )}
        {tab === "docs" && (
          <Documents
            documents={documents}
            openId={openDocId}
            setOpenId={setOpenDocId}
            reload={() => loadDocuments()}
            goToOpenings={() => setTab("jobs")}
            notify={notify}
          />
        )}
        {tab === "apps" && (
          <Applications
            applications={applications}
            dashboard={dashboard}
            reload={() => loadApplications()}
            goToOpenings={() => setTab("jobs")}
            notify={notify}
          />
        )}
        {tab === "automation" && (
          <FormFill
            profile={profile}
            applications={applications}
            requireProfile={requireProfile}
            notify={notify}
            onApplied={() => void loadApplications()}
          />
        )}
        {tab === "code" && <CodeTests notify={notify} />}
        {tab === "profile" && <ProfileView profile={profile} onSaved={onProfileSaved} notify={notify} />}
      </main>

      {toast && (
        <div className={`slip slip-${toast.kind}`} role={toast.kind === "fail" ? "alert" : "status"}>
          <p>{toast.text}</p>
          <button type="button" className="slip-close" aria-label="Dismiss message" onClick={() => setToast(null)}>
            ×
          </button>
        </div>
      )}
    </div>
  );
}

createRoot(document.getElementById("root")!).render(<App />);
