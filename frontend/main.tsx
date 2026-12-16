import { Monitoring } from "./Monitoring";
import "@fontsource-variable/inter";
import * as React from "react";
import { createRoot } from "react-dom/client";
import {
  LayoutDashboard,
  Server,
  TriangleAlert,
  Users,
  Globe,
  LogOut,
  Plus,
} from "lucide-react";
import { api, session, Session, Site, Incident, User } from "./api";
import { Login, Brand, Editor } from "./forms";
import "./style.css";

const date = (s: string) => new Date(s).toLocaleString();

function Badge({ value }: { value: string }) {
  return <span className={"tag " + value}>{value}</span>;
}

function App() {
  const [auth, enter] = React.useState(session);
  const [page, route] = React.useState(location.hash.slice(1) || "overview");
  const [sites, setSites] = React.useState<Site[]>([]);
  const [incidents, setIncidents] = React.useState<Incident[]>([]);
  const [people, setPeople] = React.useState<User[]>([]);
  const [publicList, publish] = React.useState<
    { name: string; state: string; uptime: number | null }[]
  >([]);
  const [editing, edit] = React.useState<Site | null | undefined>();
  const [error, fail] = React.useState("");
  const [notice, notify] = React.useState("");
  const [live, connect] = React.useState(false);
  const [loading, wait] = React.useState(true);
  const [revision, refresh] = React.useReducer((n) => n + 1, 0);
  const admin = auth?.user.role === "ADMIN";
  const write = admin || auth?.user.role === "DEVELOPER";
  const isPublic = page === "status";
  function logout() {
    sessionStorage.removeItem("pulse");
    enter(null);
    setSites([]);
    setPeople([]);
    setIncidents([]);
    edit(undefined);
    notify("");
    fail("");
    location.hash = "overview";
  }
  React.useEffect(() => {
    function change() {
      route(location.hash.slice(1) || "overview");
      fail("");
      edit(undefined);
    }
    window.addEventListener("hashchange", change);
    window.addEventListener("logout", logout);
    return () => {
      window.removeEventListener("hashchange", change);
      window.removeEventListener("logout", logout);
    };
  }, []);
  React.useEffect(() => {
    if (!auth) return;
    const timer = setTimeout(
      logout,
      Math.max(0, Date.parse(auth.expiresAt) - Date.now()),
    );
    let closed = false,
      socket: WebSocket,
      retry: number;
    function open() {
      socket = new WebSocket(
        (location.protocol === "https:" ? "wss://" : "ws://") +
          location.host +
          "/api/live",
        ["jwt." + auth!.token, "pulseops"],
      );
      socket.onopen = () => {
        connect(true);
        refresh();
      };
      socket.onmessage = (e) => {
        const event = JSON.parse(e.data);
        if (event.kind !== "CHECK")
          notify("Incident #" + event.incidentId + " · " + event.kind);
        refresh();
      };
      socket.onclose = () => {
        connect(false);
        if (!closed) retry = window.setTimeout(open, 5000);
      };
    }
    open();
    return () => {
      closed = true;
      clearTimeout(timer);
      clearTimeout(retry);
      socket.close();
    };
  }, [auth]);
  React.useEffect(() => {
    const timer = setInterval(refresh, 15000);
    return () => clearInterval(timer);
  }, []);
  React.useEffect(() => {
    let valid = true;
    async function pages<T>(path: string) {
      const all: T[] = [];
      for (let p = 0; ; p++) {
        const result = await api<T[] | { users: T[] }>(
          path + "?size=100&page=" + p,
        );
        const rows = Array.isArray(result) ? result : result.users;
        all.push(...rows);
        if (rows.length < 100) return all;
      }
    }
    async function load() {
      try {
        if (isPublic) {
          const result = await api<typeof publicList>("public/status");
          if (valid) publish(result);
        } else if (auth) {
          const [a, b] = await Promise.all([
            pages<Site>("services"),
            pages<Incident>("incidents"),
          ]);
          if (valid) {
            setSites(a);
            setIncidents(b);
          }
          if (admin && page === "team") {
            const users = await pages<User>("users");
            if (valid) setPeople(users);
          }
        }
      } catch (e) {
        if (valid) fail(String(e));
      } finally {
        if (valid) wait(false);
      }
    }
    load();
    return () => {
      valid = false;
    };
  }, [auth, page, revision]);
  async function update(path: string, method: string, body?: unknown) {
    try {
      fail("");
      await api(path, method, body);
      refresh();
    } catch (e) {
      fail(String(e));
    }
  }
  const warning = error && (
    <button
      className="warning"
      onClick={() => {
        fail("");
        refresh();
      }}
    >
      {error} · Retry
    </button>
  );
  if (isPublic)
    return (
      <main className="public">
        <Brand />
        <h1>Service status</h1>
        <p>Uptime over the last 24 hours</p>
        {warning}
        <article>
          {publicList.map((s, i) => (
            <div className="item" key={i}>
              <strong>{s.name}</strong>
              <span>{s.uptime ?? "—"}%</span>
              <Badge value={s.state} />
            </div>
          ))}
          {!publicList.length &&
            (loading ? "Loading…" : "No public services yet.")}
        </article>
        <a href="#overview">Back to PulseOps</a>
      </main>
    );
  if (!auth)
    return (
      <Login
        enter={(s: Session) => {
          sessionStorage.setItem("pulse", JSON.stringify(s));
          enter(s);
          wait(true);
        }}
      />
    );
  const links = [
    ["overview", "Overview", LayoutDashboard],
    ["services", "Services", Server],
    ["incidents", "Incidents", TriangleAlert],
    ["team", "Team", Users],
    ["status", "Public status", Globe],
  ] as const;
  const open = incidents.filter((i) => i.status === "OPEN").length;
  return (
    <div className="shell">
      <aside>
        <Brand />
        <nav>
          {links.map(
            ([id, label, Icon]) =>
              (admin || id !== "team") && (
                <a
                  key={id}
                  className={page === id ? "active" : ""}
                  href={"#" + id}
                >
                  <Icon size={18} />
                  {label}
                  {id === "incidents" && open > 0 && <em>{open}</em>}
                </a>
              ),
          )}
        </nav>
        <footer>
          <div className="avatar">
            {auth.user.name.slice(0, 2).toUpperCase()}
          </div>
          <strong>{auth.user.name}</strong>
          <small>{auth.user.role}</small>
          <button title="Sign out" aria-label="Sign out" onClick={logout}>
            <LogOut size={16} />
          </button>
        </footer>
      </aside>
      <main>
        <div className="row">
          <h1>
            {page === "overview"
              ? "Service overview"
              : links.find((l) => l[0] === page)?.[1]}
            <Badge value={live ? "Live" : "Reconnecting"} />
          </h1>
          {write && ["services", "overview"].includes(page) && (
            <button className="primary" onClick={() => edit(null)}>
              <Plus size={17} />
              Add service
            </button>
          )}
        </div>
        {warning}
        {notice && (
          <button className="notice" onClick={() => notify("")}>
            {notice} ×
          </button>
        )}
        {loading && <p>Loading workspace…</p>}
        {["overview", "services"].includes(page) && (
          <Monitoring
            key={page}
            manage={page === "services"}
            sites={sites}
            incidents={incidents}
            write={write}
            edit={edit}
            update={update}
            loading={loading}
          />
        )}
        {page === "incidents" && (
          <>
            {!incidents.length && <article>No incidents recorded.</article>}
            {incidents.map((i) => (
              <article className="incident" key={i.id}>
                <div className="row">
                  <h3>
                    #{i.id} · {i.name}
                  </h3>
                  <Badge value={i.status} />
                </div>
                <p>
                  Opened {date(i.opened_at)}
                  {i.resolved_at && " · Resolved " + date(i.resolved_at)}
                </p>
                <strong>
                  {i.source === "AI" ? "AI suggestion" : "Local suggestion"} ·
                  unverified
                </strong>
                <p>
                  {i.summary || "Preparing summary…"} {i.suggestions}
                </p>
                {write && (
                  <button
                    onClick={() =>
                      update("incidents/" + i.id + "/summary", "POST")
                    }
                  >
                    Regenerate suggestion
                  </button>
                )}
              </article>
            ))}
          </>
        )}
        {page === "team" && admin && (
          <article>
            {people.map((u) => (
              <div key={u.id} className="item">
                <div className="grow">
                  <strong>{u.name}</strong>
                  <small>{u.email}</small>
                </div>
                <select
                  aria-label={"Role for " + u.name}
                  disabled={u.id === auth.user.id}
                  value={u.role}
                  onChange={(e) =>
                    update("users/" + u.id + "/role", "PATCH", {
                      role: e.target.value,
                    })
                  }
                >
                  <option>VIEWER</option>
                  <option>DEVELOPER</option>
                  <option>ADMIN</option>
                </select>
              </div>
            ))}
            <p>Role changes take effect at the next login.</p>
          </article>
        )}
        {editing !== undefined && (
          <Editor
            site={editing}
            close={() => edit(undefined)}
            saved={() => {
              edit(undefined);
              refresh();
            }}
          />
        )}
      </main>
    </div>
  );
}
createRoot(document.getElementById("root")!).render(<App />);
