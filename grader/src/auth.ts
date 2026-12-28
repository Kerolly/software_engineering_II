// The shared secret (control 9 of the security review): a Bearer token compared in constant time,
// before the body is read. Only requests that fail the check are rate limited, so a flood of wrong
// secrets can cost some CPU but can never lock the backend out.

async function digest(text: string): Promise<Uint8Array> {
  return new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text)));
}

/** Compares two digests of the same length without stopping at the first difference. */
function sameDigest(a: Uint8Array, b: Uint8Array): boolean {
  let difference = a.length ^ b.length;
  for (let i = 0; i < Math.min(a.length, b.length); i++) difference |= a[i] ^ b[i];
  return difference === 0;
}

export class SecretChecker {
  private constructor(private readonly digests: Uint8Array[]) {}

  /** @param secrets the current secret, then the previous one during a rotation */
  static async create(secrets: string[]): Promise<SecretChecker> {
    return new SecretChecker(await Promise.all(secrets.map(digest)));
  }

  async matches(authorization: string | null): Promise<boolean> {
    const token = authorization?.startsWith("Bearer ") ? authorization.slice("Bearer ".length) : "";
    const candidate = await digest(token);
    // Compare with every secret, so the time does not tell which one matched.
    let matched = false;
    for (const known of this.digests) matched = sameDigest(candidate, known) || matched;
    return token !== "" && matched;
  }
}

/** Counts failed requests per client and in total, over a sliding minute. */
export class FailureLimiter {
  private readonly perClient = new Map<string, number[]>();
  private total: number[] = [];
  private static readonly WINDOW_MS = 60_000;
  /** Bounds the memory a flood of addresses can take. */
  private static readonly MAX_CLIENTS = 10_000;

  constructor(
    private readonly maxPerClient: number,
    private readonly maxTotal: number,
    private readonly now: () => number = Date.now,
  ) {}

  /** Records a failure. Returns the seconds to wait if the client is over a limit, else null. */
  record(client: string): number | null {
    const now = this.now();
    const since = now - FailureLimiter.WINDOW_MS;
    this.total = this.total.filter((at) => at > since);
    const mine = (this.perClient.get(client) ?? []).filter((at) => at > since);
    if (!this.perClient.has(client) && this.perClient.size >= FailureLimiter.MAX_CLIENTS) {
      this.perClient.clear();
    }
    const overClient = mine.length >= this.maxPerClient;
    if (overClient || this.total.length >= this.maxTotal) {
      // Requests over the limit are not recorded, so the lists stay bounded under a flood.
      this.perClient.set(client, mine);
      const oldest = (overClient ? mine : this.total)[0];
      return Math.max(1, Math.ceil((oldest + FailureLimiter.WINDOW_MS - now) / 1000));
    }
    mine.push(now);
    this.total.push(now);
    this.perClient.set(client, mine);
    return null;
  }
}

/**
 * The client's address. Render appends the connecting address to X-Forwarded-For and keeps what
 * the client sent before it, so only the last entry can be trusted (to be checked on Render, I5).
 */
export function clientAddress(request: Request, remote: string): string {
  const forwarded = request.headers.get("x-forwarded-for");
  if (forwarded) {
    const last = forwarded.split(",").at(-1)?.trim();
    if (last) return last;
  }
  return remote;
}
