import { useEffect, useState } from "react";
import { AI_API, apiRequest } from "../api";
import { Stamp } from "../components/Stamp";
import type { CodeAnalysis, ExecutionResult, HistoryRun, Notify, PipelineReport, ProviderInfo } from "../types";

type Language = "auto" | "python" | "cpp" | "gp" | "generic";

const SAMPLES: { label: string; language: Language; source: string }[] = [
  {
    label: "Python",
    language: "python",
    source:
      "def binary_search(arr: list[int], target: int) -> int:\n    left, right = 0, len(arr) - 1\n    while left <= right:\n        mid = (left + right) // 2\n        if arr[mid] == target:\n            return mid\n        elif arr[mid] < target:\n            left = mid + 1\n        else:\n            right = mid - 1\n    return -1\n",
  },
  {
    label: "GP C++",
    language: "cpp",
    source:
      "#include <string>\n#include <vector>\n\nnamespace gp {\n\nstruct Position {\n    std::string isin;\n    double quantity;\n    double price;\n};\n\nclass PositionValuation {\npublic:\n    double marketValue(const Position& p) {\n        if (p.quantity < 0) {\n            return 0.0;\n        }\n        return p.quantity * p.price;\n    }\n};\n\n}  // namespace gp\n",
  },
  {
    label: "GP rule",
    language: "gp",
    source:
      "RULE ComputeNav (portfolioId INT) {\n    SELECT SUM(market_value) INTO nav FROM positions WHERE portfolio_id = portfolioId;\n    RETURN nav;\n}\n\nPROCEDURE PostEntry (entryId INT) {\n    SELECT account_id, amount INTO accountId, amount FROM entries WHERE id = entryId;\n    UPDATE accounts SET balance = balance + amount WHERE id = accountId;\n}\n",
  },
];

const STAGE_NAMES: Record<string, string> = {
  analyze: "Analyse",
  generate: "Write tests",
  execute: "Run tests",
  persist: "Save run",
};

const writerName = (provider: string) => (provider === "bedrock" ? "AWS Bedrock" : provider === "local" ? "the offline baseline" : provider);

const list = (items: string[]) => (items.length ? items.slice(0, 6).join(", ") + (items.length > 6 ? ", …" : "") : "none");

export function CodeTests({ notify }: { notify: Notify }) {
  const [source, setSource] = useState(
    "class Solution:\n    def two_sum(self, nums: list[int], target: int) -> list[int]:\n        seen = {}\n        for i, num in enumerate(nums):\n            diff = target - num\n            if diff in seen:\n                return [seen[diff], i]\n            seen[num] = i\n        return []\n",
  );
  const [language, setLanguage] = useState<Language>("auto");
  const [providers, setProviders] = useState<ProviderInfo[] | null>(null);
  const [analysis, setAnalysis] = useState<CodeAnalysis | null>(null);
  const [tests, setTests] = useState("");
  const [result, setResult] = useState<ExecutionResult | null>(null);
  const [report, setReport] = useState<PipelineReport | null>(null);
  const [history, setHistory] = useState<HistoryRun[]>([]);
  const [busy, setBusy] = useState<"analyze" | "generate" | "execute" | "pipeline" | null>(null);

  const refreshHistory = async () => {
    try {
      setHistory((await apiRequest<{ runs: HistoryRun[] }>(AI_API, "/api/code/runs?limit=10")).runs);
    } catch {
      // history is best-effort
    }
  };

  useEffect(() => {
    apiRequest<{ providers: ProviderInfo[] }>(AI_API, "/api/code/providers").then(
      (res) => setProviders(res.providers),
      () => setProviders([]),
    );
    void refreshHistory();
  }, []);

  const analyze = async () => {
    setBusy("analyze");
    try {
      const res = await apiRequest<CodeAnalysis>(AI_API, "/api/code/analyze", {
        method: "POST",
        body: JSON.stringify({ source, language }),
      });
      setAnalysis(res);
      notify.ok(`Analysed as ${res.language}.`);
    } catch (err) {
      notify.fail(err, "Couldn't analyse the code. Check that the AI service is running on port 8000.");
    } finally {
      setBusy(null);
    }
  };

  const generate = async () => {
    setBusy("generate");
    try {
      const res = await apiRequest<{ analysis: CodeAnalysis; testSource: string; provider: string; fallback: boolean }>(
        AI_API,
        "/api/code/generate-tests",
        { method: "POST", body: JSON.stringify({ source, language }) },
      );
      setAnalysis(res.analysis);
      setTests(res.testSource);
      setResult(null);
      notify.ok(`Tests written by ${writerName(res.provider)}.`);
    } catch (err) {
      notify.fail(err, "Couldn't write tests for this code.");
    } finally {
      setBusy(null);
    }
  };

  const execute = async () => {
    if (!tests) return;
    setBusy("execute");
    try {
      const res = await apiRequest<ExecutionResult>(AI_API, "/api/code/execute-tests", {
        method: "POST",
        body: JSON.stringify({ test_source: tests, source, language }),
      });
      setResult(res);
      notify.ok(res.status === "OK" ? "All tests passed." : "Some tests failed. See the output below.");
    } catch (err) {
      notify.fail(err, "Couldn't run the tests.");
    } finally {
      setBusy(null);
    }
  };

  const pipeline = async () => {
    setBusy("pipeline");
    try {
      const res = await apiRequest<PipelineReport>(AI_API, "/api/code/pipeline", {
        method: "POST",
        body: JSON.stringify({ source, language, provider: "auto", execute: true, persist: true }),
      });
      setReport(res);
      setAnalysis(res.analysis);
      setTests(res.testSource);
      setResult(res.execution);
      notify.ok(`Run finished${res.execution ? `: ${res.execution.status === "OK" ? "tests passed" : "tests failed"}` : ""}.`);
      await refreshHistory();
    } catch (err) {
      notify.fail(err, "The full run stopped before finishing.");
    } finally {
      setBusy(null);
    }
  };

  return (
    <section aria-labelledby="code-title">
      <div className="sheet-head">
        <div>
          <h1 id="code-title">Code tests</h1>
          <p className="lede">
            Paste Python, GP C++ or GP rule code. The assistant reads its structure, writes pytest tests for it and runs them, then reports
            pass or fail with coverage.
          </p>
        </div>
        <p className="providers" aria-live="polite">
          {providers === null
            ? "Checking test writers…"
            : providers.length === 0
              ? "AI service offline"
              : providers.map((p) => (
                  <span key={p.provider} className={`provider ${p.available ? "is-ready" : ""}`} title={p.model ?? "Not configured"}>
                    {p.provider === "bedrock" ? "AWS Bedrock" : "Offline baseline"} {p.available ? "ready" : "not set up"}
                  </span>
                ))}
        </p>
      </div>

      <div className="code-bar">
        <label className="field field-inline">
          <span>Language</span>
          <select value={language} onChange={(e) => setLanguage(e.target.value as Language)}>
            <option value="auto">Detect it</option>
            <option value="python">Python</option>
            <option value="cpp">C++ (GP)</option>
            <option value="gp">GP rule language</option>
            <option value="generic">Other</option>
          </select>
        </label>
        <p className="samples">
          <span>Try a sample:</span>
          {SAMPLES.map((s) => (
            <button
              key={s.label}
              type="button"
              className="btn btn-plain btn-sm"
              onClick={() => {
                setSource(s.source);
                setLanguage(s.language);
              }}
            >
              {s.label}
            </button>
          ))}
        </p>
      </div>

      <label className="visually-hidden" htmlFor="code-source">
        Code to test
      </label>
      <textarea id="code-source" className="code" spellCheck={false} value={source} onChange={(e) => setSource(e.target.value)} />

      <div className="row-actions">
        <button type="button" className="btn btn-ink" disabled={busy !== null} onClick={() => void pipeline()}>
          {busy === "pipeline" ? "Running…" : "Analyse, test and save"}
        </button>
        <button type="button" className="btn" disabled={busy !== null} onClick={() => void analyze()}>
          {busy === "analyze" ? "Analysing…" : "Analyse only"}
        </button>
        <button type="button" className="btn" disabled={busy !== null} onClick={() => void generate()}>
          {busy === "generate" ? "Writing…" : "Write tests only"}
        </button>
      </div>

      {report && (
        <ol className="stages" aria-label="Run stages">
          {report.stages.map((s, i) => (
            <li key={i} className={s.error || s.status === "KO" ? "stage-bad" : ""}>
              <span className="stage-name">{STAGE_NAMES[s.stage] ?? s.stage}</span>
              <span className="stage-time">{s.durationMs} ms</span>
              {s.error && <span className="stage-err">{s.error}</span>}
            </li>
          ))}
        </ol>
      )}

      {(analysis || result) && (
        <div className="findings">
          {analysis && (
            <div>
              <h2>Structure</h2>
              <dl className="facts">
                <div>
                  <dt>Language</dt>
                  <dd>{analysis.language}</dd>
                </div>
                <div>
                  <dt>Lines</dt>
                  <dd>{analysis.lines}</dd>
                </div>
                <div>
                  <dt>Complexity</dt>
                  <dd>{analysis.complexity}</dd>
                </div>
                <div className="fact-wide">
                  <dt>Functions</dt>
                  <dd>
                    {analysis.functions.length} <span className="fact-detail">{list(analysis.functions)}</span>
                  </dd>
                </div>
                <div className="fact-wide">
                  <dt>Classes</dt>
                  <dd>
                    {analysis.classes.length} <span className="fact-detail">{list(analysis.classes)}</span>
                  </dd>
                </div>
                <div className="fact-wide">
                  <dt>Imports</dt>
                  <dd>
                    {analysis.imports.length} <span className="fact-detail">{list(analysis.imports)}</span>
                  </dd>
                </div>
              </dl>
              {report && (
                <p className="meta">
                  Tests written by {writerName(report.provider)}
                  {report.model && report.provider === "bedrock" ? ` (${report.model})` : ""}
                  {report.fallback && report.notes.length === 0 ? " because Bedrock wasn't available" : ""}.
                  {report.runId != null ? ` Saved as run ${report.runId}.` : ""}
                </p>
              )}
              {report && report.notes.length > 0 && (
                <ul className="notes">
                  {report.notes.map((n, i) => (
                    <li key={i}>{n}</li>
                  ))}
                </ul>
              )}
            </div>
          )}
          {result && (
            <div className="verdict">
              <Stamp label={result.status} size="lg" fresh />
              <p>
                {result.status === "OK" ? "All tests passed" : "Tests failed"}, exit code {result.exitCode}
                {result.coverage != null ? `, ${result.coverage}% line coverage` : ""}.
              </p>
            </div>
          )}
        </div>
      )}

      {tests && (
        <div className="tests-block">
          <div className="block-head">
            <h2>Generated tests</h2>
            <button type="button" className="btn btn-sm" disabled={busy !== null} onClick={() => void execute()}>
              {busy === "execute" ? "Running…" : "Run these tests"}
            </button>
          </div>
          <label className="visually-hidden" htmlFor="code-tests">
            Generated tests, editable
          </label>
          <textarea id="code-tests" className="code code-tests" spellCheck={false} value={tests} onChange={(e) => setTests(e.target.value)} />
        </div>
      )}

      {result && (
        <div className="tests-block">
          <h2>pytest output</h2>
          <pre className="output">{result.output}</pre>
        </div>
      )}

      {history.length > 0 && (
        <div className="tests-block">
          <div className="block-head">
            <h2>Past runs</h2>
            <button type="button" className="btn btn-plain btn-sm" onClick={() => void refreshHistory()}>
              Refresh
            </button>
          </div>
          <div className="table-wrap">
            <table className="runs">
              <thead>
                <tr>
                  <th scope="col">Run</th>
                  <th scope="col">Language</th>
                  <th scope="col">Written by</th>
                  <th scope="col" className="num">Functions</th>
                  <th scope="col" className="num">Classes</th>
                  <th scope="col" className="num">Complexity</th>
                  <th scope="col">Result</th>
                  <th scope="col" className="num">Coverage</th>
                </tr>
              </thead>
              <tbody>
                {history.map((run) => (
                  <tr key={run.id}>
                    <td>{run.id}</td>
                    <td>{run.language}</td>
                    <td>
                      {run.provider === "bedrock" ? "AWS Bedrock" : run.provider === "local" ? "Offline baseline" : run.provider}
                      {run.model && run.provider === "bedrock" ? ` (${run.model})` : ""}
                    </td>
                    <td className="num">{run.functionsCount}</td>
                    <td className="num">{run.classesCount}</td>
                    <td className="num">{run.complexity}</td>
                    <td className={run.testStatus === "OK" ? "res-ok" : run.testStatus ? "res-ko" : ""}>
                      {run.testStatus === "OK" ? "Passed" : run.testStatus ? "Failed" : "Not run"}
                    </td>
                    <td className="num">{run.coverage != null ? `${run.coverage}%` : "–"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </section>
  );
}
