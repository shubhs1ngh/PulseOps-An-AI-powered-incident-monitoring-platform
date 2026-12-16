import * as React from "react";
import {
  Search,
  ArrowUpRight,
  CircleAlert,
  Pencil,
  Pause,
  Play,
  Trash2,
  Activity,
  ChevronRight,
  Server,
} from "lucide-react";
import { api, Metrics, Site, Incident, Point } from "./api";

const status = (s: Site) => (s.active ? s.state : "PAUSED");
const units = (n: number | null | undefined, suffix: string) =>
  n == null ? "—" : n + suffix;
const hour = 3600000;
const stamp = (i: number) =>
  new Date(i * hour).toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
function buckets(points: Point[], hours: number) {
  const end = Math.floor(Date.now() / hour);
  const byHour = new Map(
    points.map((p) => [Math.floor(Date.parse(p.time) / hour), p]),
  );
  return Array.from({ length: hours }, (_, i) => ({
    time: end - hours + 1 + i,
    value: byHour.get(end - hours + 1 + i),
  }));
}

function History({ metrics, hours }: { metrics?: Metrics; hours: number }) {
  const cells = buckets(metrics?.points || [], hours);
  const width = hours / 24;
  return (
    <div className="history" aria-label="Hourly uptime history">
      {Array.from({ length: 24 }, (_, index) => {
        const group = cells.slice(index * width, (index + 1) * width);
        const results = group.flatMap((c) => (c.value ? [c.value.uptime] : []));
        const low = Math.min(...results);
        const label = !results.length
          ? "No checks"
          : (width === 1 ? "" : "Lowest hourly uptime ") + low + "%";
        return (
          <i
            key={index}
            title={stamp(group[0].time) + " · " + label}
            className={
              !results.length
                ? ""
                : low === 100
                  ? "good"
                  : low === 0
                    ? "bad"
                    : "partial"
            }
          />
        );
      })}
    </div>
  );
}

function Performance({
  site,
  hours,
  data,
}: {
  site: Site;
  hours: number;
  data?: Metrics;
}) {
  const cells = buckets(data?.points || [], hours);
  const [hover, focus] = React.useState<number | null>(null);
  const max = Math.max(
    50,
    Math.ceil(Math.max(...cells.map((c) => c.value?.latency || 0)) / 50) * 50,
  );
  const x = (i: number) => (i * 1000) / (hours - 1);
  const y = (v: number) => 135 - (130 * v) / max;
  const lines: string[] = [];
  cells.forEach(({ value }, i) => {
    if (!value) return;
    if (!cells[i - 1]?.value) lines.push("");
    lines[lines.length - 1] += " " + x(i) + "," + y(value.latency);
  });
  const point = hover == null ? null : cells[hover];
  return (
    <section className="performance">
      <div className="row">
        <h3>
          <Activity size={17} />
          Response time <span> / </span>
          {site.name}
        </h3>
        <small>
          {data?.totals.checks.toLocaleString() ?? "—"} checks ·{" "}
          {units(data?.totals.latency, " ms")} average
        </small>
      </div>
      {!lines.length ? (
        <p>
          {data ? "No measurements in this period." : "Loading measurements…"}
        </p>
      ) : (
        <>
          <div
            className="graph"
            onPointerLeave={() => focus(null)}
            onPointerMove={(e) => {
              const box = e.currentTarget.getBoundingClientRect();
              focus(
                Math.max(
                  0,
                  Math.min(
                    hours - 1,
                    Math.round(
                      ((e.clientX - box.left) / box.width) * (hours - 1),
                    ),
                  ),
                ),
              );
            }}
          >
            {[max, max / 2, 0].map((v) => (
              <div
                className="gridline"
                key={v}
                style={{ top: y(v) / 1.4 + "%" }}
              >
                <small>{v} ms</small>
              </div>
            ))}
            <svg
              viewBox="0 0 1000 140"
              preserveAspectRatio="none"
              role="img"
              aria-label="Hourly average response times"
            >
              <defs>
                <linearGradient id="shade" x1="0" y1="0" x2="0" y2="1">
                  <stop stopColor="#a398ff" stopOpacity=".32" />
                  <stop offset="1" stopColor="#a398ff" stopOpacity=".01" />
                </linearGradient>
              </defs>
              {lines.map((line, i) => {
                const values = line.trim().split(" ");
                const start = values[0].split(",")[0],
                  end = values[values.length - 1].split(",")[0];
                return (
                  <g key={i}>
                    <polygon
                      points={start + ",135 " + line + " " + end + ",135"}
                      fill="url(#shade)"
                    />
                    <polyline
                      points={line}
                      fill="none"
                      stroke="#ab9bff"
                      strokeWidth="2"
                      vectorEffect="non-scaling-stroke"
                    />
                  </g>
                );
              })}
            </svg>
            {cells.map(({ value }, i) =>
              value && (!cells[i + 1]?.value || hover === i) ? (
                <i
                  key={i}
                  style={{
                    left: x(i) / 10 + "%",
                    top: y(value.latency) / 1.4 + "%",
                  }}
                />
              ) : null,
            )}
            {point && hover !== null && (
              <div
                className="tip"
                style={{
                  left: x(hover) / 10 + "%",
                  transform: hover > hours / 2 ? "translateX(-100%)" : "",
                }}
              >
                {stamp(point.time)}
                <br />
                {units(point.value?.latency, " ms")} ·{" "}
                {units(point.value?.uptime, "%")}
              </div>
            )}
          </div>
          <div className="axis">
            {[0, 0.25, 0.5, 0.75, 1].map((f) => (
              <small key={f}>
                {f === 1
                  ? "Now"
                  : new Date(
                      cells[Math.round(f * (hours - 1))].time * hour,
                    ).toLocaleString(
                      undefined,
                      hours === 24 ? { hour: "numeric" } : { weekday: "short" },
                    )}
              </small>
            ))}
          </div>
        </>
      )}
    </section>
  );
}

type Props = {
  sites: Site[];
  incidents: Incident[];
  write: boolean;
  manage: boolean;
  edit: (s: Site | null) => void;
  update: (p: string, m: string, b?: unknown) => void;
  loading: boolean;
};
export function Monitoring({
  sites,
  incidents,
  write,
  manage,
  edit,
  update,
  loading,
}: Props) {
  const [query, search] = React.useState("");
  const [filter, select] = React.useState("ALL");
  const [range, period] = React.useState("24h");
  const [chosen, choose] = React.useState(0);
  const [page, go] = React.useState(0);
  const [data, save] = React.useState<Record<number, Metrics>>({});
  const [failed, setFailed] = React.useState(false);
  const [retry, again] = React.useReducer((n) => n + 1, 0);
  const input = React.useRef<HTMLInputElement>(null);
  const sorted = [...sites].sort(
    (a, b) => Number(status(b) === "DOWN") - Number(status(a) === "DOWN"),
  );
  const filtered = sorted.filter(
    (s) =>
      (filter === "ALL" || status(s) === filter) &&
      [s.name, s.url]
        .join(" ")
        .toLowerCase()
        .includes(query.trim().toLowerCase()),
  );
  const last = Math.max(0, Math.ceil(filtered.length / 8) - 1);
  const current = Math.min(page, last);
  const rows = filtered.slice(current * 8, current * 8 + 8);
  const selected = rows.find((s) => s.id === chosen) || rows[0];
  const active = incidents.filter((i) => i.status === "OPEN");
  const hours = range === "24h" ? 24 : 168;
  const ids = rows.map((s) => s.id).join(",");
  const states = rows.map(status).join(",");
  React.useEffect(() => {
    function key(e: KeyboardEvent) {
      if (e.key === "/" && document.activeElement === document.body) {
        e.preventDefault();
        input.current?.focus();
      }
    }
    document.addEventListener("keydown", key);
    return () => document.removeEventListener("keydown", key);
  }, []);
  React.useEffect(() => {
    let valid = true;
    const controller = new AbortController();
    async function load() {
      const records: Record<number, Metrics> = {};
      let errors = false;
      await Promise.all(
        rows.map(async (s) => {
          try {
            records[s.id] = await api<Metrics>(
              "services/" + s.id + "/metrics?range=" + range,
              "GET",
              undefined,
              controller.signal,
            );
          } catch {
            errors = true;
          }
        }),
      );
      if (valid) {
        save(records);
        setFailed(errors);
      }
    }
    load();
    const timer = setInterval(load, 60000);
    return () => {
      valid = false;
      clearInterval(timer);
      controller.abort();
    };
  }, [ids, states, range, retry]);
  return (
    <>
      {!manage && active.length > 0 && (
        <a href="#incidents" className="outage">
          <CircleAlert size={17} />
          <strong>
            {active.length} open incident{active.length !== 1 ? "s" : ""}
          </strong>
          <span>
            {active[0].name} · Opened{" "}
            {new Date(active[0].opened_at).toLocaleString(undefined, {
              month: "short",
              day: "numeric",
              hour: "numeric",
              minute: "2-digit",
            })}
          </span>
          <b>
            View incidents <ArrowUpRight size={15} />
          </b>
        </a>
      )}
      <div className="tools">
        <div className="filters">
          {["ALL", "UP", "DOWN", "PAUSED", "PENDING"].map((key, i) => {
            const n =
              key === "ALL"
                ? sites.length
                : sites.filter((s) => status(s) === key).length;
            return n || key === filter || i < 3 ? (
              <button
                key={key}
                aria-pressed={key === filter}
                onClick={() => {
                  select(key);
                  go(0);
                }}
              >
                {["All", "Up", "Down", "Paused", "Pending"][i]} <em>{n}</em>
              </button>
            ) : null;
          })}
        </div>
        <div className="find">
          <Search size={15} />
          <input
            ref={input}
            type="search"
            placeholder="Find a service"
            aria-label="Find a service"
            value={query}
            onChange={(e) => {
              search(e.target.value);
              go(0);
            }}
          />
          <kbd>/</kbd>
        </div>
        <select
          aria-label="Time range"
          value={range}
          onChange={(e) => {
            save({});
            period(e.target.value);
          }}
        >
          <option value="24h">Last 24 hours</option>
          <option value="7d">Last 7 days</option>
        </select>
      </div>
      {failed && (
        <button className="warning" onClick={again}>
          Some metrics are unavailable. Retry
        </button>
      )}
      <div className={"monitors " + (manage && write ? "editable" : "")}>
        <div className="monitor labels">
          <span>Service</span>
          <span>Status</span>
          <span>Uptime history · {range}</span>
          <span>Uptime</span>
          <span>Avg. latency</span>
          <span>{manage && write ? "Actions" : ""}</span>
        </div>
        {rows.map((s) => {
          const metrics = data[s.id];
          return (
            <div
              key={s.id}
              className={
                "monitor " + (selected === s && !manage ? "selected" : "")
              }
            >
              <button
                className="name"
                onClick={() => {
                  choose(s.id);
                  if (manage && write) edit(s);
                  else
                    document
                      .querySelector(".performance")
                      ?.scrollIntoView({
                        behavior: "smooth",
                        block: "nearest",
                      });
                }}
              >
                <span className={"dot " + status(s)} />
                <span>
                  <strong>{s.name}</strong>
                  <small title={s.url}>
                    {s.method} · {s.url.replace(/^https?:\/\//, "")}
                  </small>
                </span>
              </button>
              <span className={"state " + status(s)}>
                {status(s).toLowerCase()}
              </span>
              <History metrics={metrics} hours={hours} />
              <span className="number">
                {units(metrics?.totals.uptime, "%")}
              </span>
              <span className="number">
                {units(metrics?.totals.latency, " ms")}
              </span>
              {manage && write ? (
                <div className="actions">
                  <button
                    title={s.active ? "Pause" : "Resume"}
                    onClick={() =>
                      update("services/" + s.id, "PUT", {
                        ...s,
                        active: !s.active,
                      })
                    }
                  >
                    {s.active ? <Pause size={15} /> : <Play size={15} />}
                  </button>
                  <button title="Edit" onClick={() => edit(s)}>
                    <Pencil size={15} />
                  </button>
                  <button
                    title="Delete"
                    onClick={() =>
                      confirm(
                        "Delete " + s.name + " and its complete history?",
                      ) && update("services/" + s.id, "DELETE")
                    }
                  >
                    <Trash2 size={15} />
                  </button>
                </div>
              ) : (
                <button
                  aria-label={"Inspect " + s.name}
                  className="inspect"
                  onClick={() => {
                    choose(s.id);
                    document
                      .querySelector(".performance")
                      ?.scrollIntoView({
                        behavior: "smooth",
                        block: "nearest",
                      });
                  }}
                >
                  <ChevronRight size={16} />
                </button>
              )}
            </div>
          );
        })}
        {!rows.length && (
          <div className="empty">
            <Server />
            <h3>
              {loading
                ? "Loading services…"
                : sites.length
                  ? "No services match"
                  : "No services yet"}
            </h3>
            {sites.length ? (
              <button
                onClick={() => {
                  search("");
                  select("ALL");
                  go(0);
                }}
              >
                Clear filters
              </button>
            ) : (
              !loading && (
                <p>
                  {write
                    ? "Add your first endpoint to start collecting uptime and latency."
                    : "Services will appear here when your team adds them."}
                </p>
              )
            )}
          </div>
        )}
      </div>
      {last > 0 && (
        <div className="row pages">
          <button disabled={!current} onClick={() => go(current - 1)}>
            Previous
          </button>
          {current + 1} / {last + 1}
          <button disabled={current === last} onClick={() => go(current + 1)}>
            Next
          </button>
        </div>
      )}
      {selected && (!manage || !write) && (
        <Performance
          key={selected.id + range}
          site={selected}
          hours={hours}
          data={data[selected.id]}
        />
      )}
    </>
  );
}
