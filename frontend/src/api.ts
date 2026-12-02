export const API = import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080";
export const AI_API = import.meta.env.VITE_AI_SERVICE_URL ?? "http://localhost:8000";

export async function apiRequest<T>(baseUrl: string, path: string, options?: RequestInit): Promise<T> {
  const response = await fetch(`${baseUrl}${path}`, {
    headers: { "Content-Type": "application/json" },
    ...options,
  });
  if (!response.ok) {
    const body = await response.json().catch(() => ({ error: "Request failed" }));
    throw new Error(body.error || body.detail || `Request failed with status ${response.status}`);
  }
  return response.status === 204 ? (undefined as T) : response.json();
}

export const errorText = (err: unknown, fallback: string) => (err instanceof Error ? err.message : fallback);

export const splitList = (text: string) =>
  text
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
