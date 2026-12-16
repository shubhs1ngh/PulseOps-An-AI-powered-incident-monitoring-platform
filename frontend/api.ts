export type User = { id: number; name: string; email: string; role: string };
export type Session = { token: string; expiresAt: string; user: User };
export type Site = {
  id: number;
  name: string;
  url: string;
  method: string;
  expectedStatus: number;
  intervalSec: number;
  timeoutMs: number;
  active: boolean;
  isPublic: boolean;
  state: string;
};
export type Incident = {
  id: number;
  name: string;
  status: string;
  opened_at: string;
  resolved_at?: string;
  summary?: string;
  suggestions?: string;
  source?: string;
};
export type Point = { time: string; latency: number; uptime: number };
export type Metrics = {
  points: Point[];
  totals: { checks: number; latency: number | null; uptime: number | null };
};

export function session(): Session | null {
  return JSON.parse(sessionStorage.getItem("pulse") || "null");
}

export async function api<T>(
  path: string,
  method = "GET",
  body?: unknown,
  signal?: AbortSignal,
): Promise<T> {
  const headers = new Headers({ "Content-Type": "application/json" });
  const login = session();
  if (login && !path.startsWith("public/"))
    headers.set("Authorization", "Bearer " + login.token);
  const response = await fetch("/api/" + path, {
    method,
    headers,
    signal,
    body: JSON.stringify(body),
  });
  if (response.status === 204) return undefined as T;
  const data = await response.json();
  if (!response.ok) {
    if (login && response.status === 401)
      window.dispatchEvent(new Event("logout"));
    const details = Object.entries(data.fieldErrors || {}).map(
      ([key, value]) => key + " " + value,
    );
    throw Error(details.join(", ") || data.message || "Request failed");
  }
  return data;
}
