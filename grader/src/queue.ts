// One submission runs at a time; the others wait here, in order. When the queue is full the
// grader answers 503. A request whose caller closes the connection leaves the queue at once.

export class QueueFullError extends Error {}
export class LeftQueueError extends Error {}

interface Waiter {
  start: () => void;
  leave: () => void;
}

export class Queue {
  private running = false;
  private readonly waiting: Waiter[] = [];

  /** @param capacity requests in the queue at once, the running one included */
  constructor(private readonly capacity: number) {}

  get size(): number {
    return this.waiting.length + (this.running ? 1 : 0);
  }

  /**
   * Waits for this request's turn and runs task. Throws QueueFullError when the queue is full,
   * and LeftQueueError when the signal aborts while the request waits.
   */
  async run<T>(signal: AbortSignal, task: () => Promise<T>): Promise<T> {
    if (this.size >= this.capacity) throw new QueueFullError();
    if (this.running) await this.wait(signal);
    else this.running = true;
    try {
      return await task();
    } finally {
      const next = this.waiting.shift();
      if (next) next.start();
      else this.running = false;
    }
  }

  private wait(signal: AbortSignal): Promise<void> {
    return new Promise((resolve, reject) => {
      const waiter: Waiter = {
        start: () => {
          signal.removeEventListener("abort", waiter.leave);
          resolve();
        },
        leave: () => {
          const at = this.waiting.indexOf(waiter);
          if (at >= 0) this.waiting.splice(at, 1);
          reject(new LeftQueueError());
        },
      };
      if (signal.aborted) {
        reject(new LeftQueueError());
        return;
      }
      signal.addEventListener("abort", waiter.leave, { once: true });
      this.waiting.push(waiter);
    });
  }
}
