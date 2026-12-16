// One JSON line per event. Never the code, stdout, a produced value, the Authorization header
// or the secret (docs/design/grader.md, section 2).

export type LogEntry = { event: string } & Record<string, string | number | null | string[]>;

let enabled = true;

/** Tests turn logging off to keep their output readable. */
export function setLogging(on: boolean) {
  enabled = on;
}

export function log(entry: LogEntry) {
  if (enabled) console.log(JSON.stringify({ time: new Date().toISOString(), ...entry }));
}
