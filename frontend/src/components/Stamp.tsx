type Ink = "green" | "red" | "blue" | "grey";

const inkFor: Record<string, Ink> = {
  APPROVED: "green",
  OK: "green",
  OFFERED: "green",
  ACCEPTED: "green",
  SUBMITTED: "green",
  KO: "red",
  REJECTED: "red",
  FAILED: "red",
  APPLIED: "blue",
  INTERVIEWING: "blue",
  INTERVIEW: "blue",
  READY_TO_APPLY: "blue",
  PREFILLED: "blue",
};

/** Rubber-stamp mark. Only used for real states: document approval, pipeline status, test verdict. */
export function Stamp({ label, ink, size = "md", fresh = false }: { label: string; ink?: Ink; size?: "sm" | "md" | "lg"; fresh?: boolean }) {
  const resolved = ink ?? inkFor[label.toUpperCase()] ?? "grey";
  return (
    <span className={`stamp stamp-${resolved} stamp-${size}${fresh ? " stamp-fresh" : ""}`} role="status">
      {label.replace(/_/g, " ")}
    </span>
  );
}

/** SVG filter that gives stamps their uneven ink. Rendered once in the app shell. */
export function StampFilter() {
  return (
    <svg width="0" height="0" aria-hidden="true" style={{ position: "absolute" }}>
      <filter id="stamp-ink">
        <feTurbulence type="fractalNoise" baseFrequency="0.75" numOctaves="2" seed="7" result="noise" />
        <feColorMatrix in="noise" type="matrix" values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 -1.6 1.75" result="mask" />
        <feComposite in="SourceGraphic" in2="mask" operator="in" />
      </filter>
    </svg>
  );
}
