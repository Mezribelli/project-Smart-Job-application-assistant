import { useEffect, useState } from "react";
import { API, apiRequest } from "../api";
import { Stamp } from "../components/Stamp";
import type { DocumentItem, Notify } from "../types";

type Props = {
  documents: DocumentItem[];
  openId: number | null;
  setOpenId: (id: number | null) => void;
  reload: () => Promise<void>;
  goToOpenings: () => void;
  notify: Notify;
};

const typeName = (t: DocumentItem["type"]) => (t === "CV" ? "CV" : "Cover letter");

export function Documents({ documents, openId, setOpenId, reload, goToOpenings, notify }: Props) {
  const open = documents.find((d) => d.id === openId) ?? documents[0];
  const [editing, setEditing] = useState(false);
  const [text, setText] = useState("");
  const [justApproved, setJustApproved] = useState<number | null>(null);

  useEffect(() => {
    setEditing(false);
  }, [open?.id]);

  if (documents.length === 0) {
    return (
      <section aria-labelledby="docs-title">
        <div className="sheet-head">
          <div>
            <h1 id="docs-title">Documents</h1>
            <p className="lede">CVs and cover letters drafted for a specific opening.</p>
          </div>
        </div>
        <div className="empty">
          <p>No drafts yet. Pick an opening and choose Draft CV or Draft cover letter.</p>
          <button type="button" className="btn btn-ink" onClick={goToOpenings}>
            Go to openings
          </button>
        </div>
      </section>
    );
  }

  const drafts = documents.filter((d) => d.status === "DRAFT").length;

  const save = async (doc: DocumentItem) => {
    try {
      await apiRequest<DocumentItem>(API, `/api/documents/${doc.id}`, { method: "PUT", body: JSON.stringify({ content: text }) });
      setEditing(false);
      notify.ok(`${typeName(doc.type)} saved. It's back to draft until you approve it.`);
      await reload();
    } catch (err) {
      notify.fail(err, "Couldn't save your changes.");
    }
  };

  const approve = async (doc: DocumentItem) => {
    try {
      await apiRequest<DocumentItem>(API, `/api/documents/${doc.id}/approve`, { method: "POST" });
      setJustApproved(doc.id);
      notify.ok(`${typeName(doc.type)} for ${doc.job.company} approved.`);
      await reload();
    } catch (err) {
      notify.fail(err, "Couldn't approve the document.");
    }
  };

  const copy = async (doc: DocumentItem) => {
    try {
      await navigator.clipboard.writeText(doc.content);
      notify.ok("Copied to the clipboard.");
    } catch (err) {
      notify.fail(err, "Couldn't copy. Select the text and copy it by hand.");
    }
  };

  return (
    <section aria-labelledby="docs-title">
      <div className="sheet-head">
        <div>
          <h1 id="docs-title">Documents</h1>
          <p className="lede">
            {documents.length} {documents.length === 1 ? "document" : "documents"},{" "}
            {drafts === 0 ? "all approved." : `${drafts} waiting for your approval.`} Nothing is sent until you approve it.
          </p>
        </div>
      </div>

      <div className="docs">
        <ul className="doc-list" aria-label="Your documents">
          {documents.map((doc) => (
            <li key={doc.id}>
              <button type="button" className="doc-pick" aria-current={doc.id === open?.id ? "true" : undefined} onClick={() => setOpenId(doc.id)}>
                <span className="doc-pick-type">{typeName(doc.type)}</span>
                <span className="doc-pick-job">
                  {doc.job.title}, {doc.job.company}
                </span>
                <span className={`doc-pick-state ${doc.status === "APPROVED" ? "is-approved" : ""}`}>
                  {doc.status === "APPROVED" ? "Approved" : "Draft"}
                </span>
              </button>
            </li>
          ))}
        </ul>

        {open && (
          <article className="paper" aria-label={`${typeName(open.type)} for ${open.job.company}`}>
            <header className="paper-head">
              <div>
                <h2>{typeName(open.type)}</h2>
                <p className="meta">
                  For {open.job.title} at {open.job.company}
                </p>
              </div>
              <Stamp label={open.status} fresh={justApproved === open.id && open.status === "APPROVED"} />
            </header>

            {editing ? (
              <>
                <label className="visually-hidden" htmlFor="doc-editor">
                  Document text
                </label>
                <textarea id="doc-editor" className="typed typed-edit" value={text} onChange={(e) => setText(e.target.value)} />
                <div className="row-actions">
                  <button type="button" className="btn btn-ink" onClick={() => void save(open)}>
                    Save changes
                  </button>
                  <button type="button" className="btn btn-plain" onClick={() => setEditing(false)}>
                    Cancel
                  </button>
                </div>
              </>
            ) : (
              <>
                <div className="typed">{open.content}</div>
                <div className="row-actions">
                  {open.status !== "APPROVED" && (
                    <button type="button" className="btn btn-ink" onClick={() => void approve(open)}>
                      Approve
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn"
                    onClick={() => {
                      setText(open.content);
                      setEditing(true);
                    }}
                  >
                    Edit
                  </button>
                  <button type="button" className="btn btn-plain" onClick={() => void copy(open)}>
                    Copy text
                  </button>
                </div>
              </>
            )}
          </article>
        )}
      </div>
    </section>
  );
}
