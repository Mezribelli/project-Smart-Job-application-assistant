export type Profile = {
  id?: number;
  fullName: string;
  email: string;
  phone?: string;
  professionalTitle?: string;
  preferredLocation?: string;
  education?: string;
  desiredEmploymentType?: string;
  yearsOfExperience?: number;
  skills: string[];
};

export type Job = {
  id: number;
  title: string;
  company: string;
  location: string;
  employmentType?: string;
  description: string;
  skills: string[];
  status: string;
  minimumExperienceYears?: number;
};

export type MatchResult = {
  score: number;
  matchingSkills: string[];
  missingSkills: string[];
  recommendation: string;
};

export type ApplicationStatus = "DRAFT" | "APPLIED" | "INTERVIEWING" | "OFFERED" | "REJECTED";

export type Application = {
  id: number;
  status: ApplicationStatus;
  notes?: string;
  job: Job;
  createdAt: string;
  updatedAt: string;
  appliedAt?: string | null;
};

export type Dashboard = {
  total: number;
  byStatus: Record<string, number>;
};

export type DocumentItem = {
  id: number;
  type: "CV" | "COVER_LETTER";
  status: "DRAFT" | "APPROVED";
  content: string;
  createdAt: string;
  job: Job;
};

export type AutomationField = {
  fieldName: string;
  value: string;
  supported: boolean;
};

export type AutomationPreview = {
  url: string;
  fields: AutomationField[];
  submissionConfirmed: boolean;
};

export type SeleniumResult = {
  url: string;
  status: string;
  fieldsFilled: string[];
  executionLogs: string[];
  submitted: boolean;
  applicationId: number | null;
  documentsSent: number[];
};

export type CodeAnalysis = {
  language: string;
  functions: string[];
  classes: string[];
  imports: string[];
  lines: number;
  complexity: number;
};

export type ProviderInfo = {
  provider: string;
  available: boolean;
  model?: string | null;
  region?: string;
};

export type PipelineStage = {
  stage: string;
  durationMs: number;
  status?: string;
  coverage?: number | null;
  provider?: string;
  runId?: number;
  error?: string;
};

export type ExecutionResult = {
  status: string;
  exitCode: number;
  output: string;
  coverage?: number | null;
  coverageAvailable?: boolean;
};

export type PipelineReport = {
  analysis: CodeAnalysis;
  testSource: string;
  provider: string;
  model?: string | null;
  notes: string[];
  rationale: string;
  fallback: boolean;
  execution: ExecutionResult | null;
  runId: number | null;
  stages: PipelineStage[];
};

export type HistoryRun = {
  id: number;
  language: string;
  provider: string;
  model?: string | null;
  functionsCount: number;
  classesCount: number;
  complexity: number;
  testStatus?: string | null;
  coverage?: number | null;
  createdAt?: string | null;
};

export type Notify = {
  ok: (message: string) => void;
  fail: (err: unknown, fallback: string) => void;
};
