import * as React from "react";
import { api, Session, Site } from "./api";
import { X } from "lucide-react";

export function Brand() {
  return (
    <strong className="brand">
      <svg viewBox="0 0 32 32" width="31" height="31" fill="none">
        <path
          d="M3 17h5L13 5l6 22 5-12h5"
          stroke="currentColor"
          strokeWidth="4"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
      PulseOps
    </strong>
  );
}

export function Login({ enter }: { enter: (data: Session) => void }) {
  const [register, toggle] = React.useState(false);
  const [message, set] = React.useState("");
  const [busy, wait] = React.useState(false);
  async function submit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const fields = Object.fromEntries(new FormData(e.currentTarget));
    wait(true);
    try {
      if (register) await api("auth/register", "POST", fields);
      enter(
        await api<Session>("auth/login", "POST", {
          email: fields.email,
          password: fields.password,
        }),
      );
    } catch (error) {
      set(String(error));
    } finally {
      wait(false);
    }
  }
  return (
    <main className="login">
      <section>
        <Brand />
        <h1>Service monitoring</h1>
        <p>Track uptime, investigate outages and follow recovery.</p>
        <a href="#status">View public status ↗</a>
      </section>
      <form onSubmit={submit}>
        <h2>{register ? "Create account" : "Sign in"}</h2>
        {register && (
          <label>
            Name
            <input name="name" required maxLength={100} />
          </label>
        )}
        <label>
          Email
          <input type="email" name="email" required />
        </label>
        <label>
          Password
          <input
            type="password"
            name="password"
            required
            minLength={8}
            maxLength={72}
          />
        </label>
        <p role="alert">{message}</p>
        <button className="primary" disabled={busy}>
          {busy ? "Please wait…" : register ? "Register" : "Sign in"}
        </button>
        <button
          type="button"
          onClick={() => {
            toggle(!register);
            set("");
          }}
        >
          {register ? "Back to sign in" : "Create viewer account"}
        </button>
      </form>
    </main>
  );
}

export function Editor({
  site,
  close,
  saved,
}: {
  site: Site | null;
  close: () => void;
  saved: () => void;
}) {
  const [message, set] = React.useState("");
  const [busy, wait] = React.useState(false);
  async function submit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    const body = {
      name: f.get("name"),
      url: f.get("url"),
      method: f.get("method"),
      expectedStatus: Number(f.get("expectedStatus")),
      intervalSec: Number(f.get("intervalSec")),
      timeoutMs: Number(f.get("timeoutMs")),
      active: f.has("active"),
      isPublic: f.has("isPublic"),
    };
    wait(true);
    try {
      await api(
        site ? "services/" + site.id : "services",
        site ? "PUT" : "POST",
        body,
      );
      saved();
    } catch (error) {
      set(String(error));
    } finally {
      wait(false);
    }
  }
  return (
    <div className="overlay">
      <form onSubmit={submit}>
        <div className="row">
          <h2>{site ? "Edit service" : "Add service"}</h2>
          <button type="button" aria-label="Close" onClick={close}>
            <X />
          </button>
        </div>
        <label>
          Service name
          <input
            name="name"
            required
            maxLength={100}
            defaultValue={site?.name}
            placeholder="Payments API"
          />
        </label>
        <label>
          Public URL
          <input
            type="url"
            name="url"
            required
            defaultValue={site?.url}
            placeholder="https://example.com/health"
          />
        </label>
        <div className="pair">
          <label>
            Method
            <select name="method" defaultValue={site?.method}>
              <option>GET</option>
              <option>HEAD</option>
            </select>
          </label>
          <label>
            Expected status
            <input
              type="number"
              required
              min={100}
              max={599}
              name="expectedStatus"
              defaultValue={site?.expectedStatus ?? 200}
            />
          </label>
          <label>
            Interval (seconds)
            <input
              type="number"
              required
              min={30}
              max={86400}
              name="intervalSec"
              defaultValue={site?.intervalSec ?? 60}
            />
          </label>
          <label>
            Timeout (ms)
            <input
              type="number"
              required
              min={100}
              max={60000}
              name="timeoutMs"
              defaultValue={site?.timeoutMs ?? 5000}
            />
          </label>
        </div>
        <label>
          <input
            type="checkbox"
            name="active"
            defaultChecked={site?.active ?? true}
          />{" "}
          Monitoring enabled
        </label>
        <label>
          <input
            type="checkbox"
            name="isPublic"
            defaultChecked={site?.isPublic}
          />{" "}
          Show name and uptime publicly
        </label>
        <p role="alert">{message}</p>
        <button className="primary" disabled={busy}>
          {busy ? "Validating…" : "Save service"}
        </button>
      </form>
    </div>
  );
}
