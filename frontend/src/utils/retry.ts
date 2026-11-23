/** Runs `fn` up to `attempts` times, waiting 500 ms × attempt between tries. Rethrows the last error. */
export async function withRetry<T>(fn: () => Promise<T>, attempts = 3): Promise<T> {
  let lastError: unknown
  for (let attempt = 1; attempt <= attempts; attempt++) {
    try {
      return await fn()
    } catch (err) {
      lastError = err
      if (attempt < attempts) await new Promise((r) => setTimeout(r, 500 * attempt))
    }
  }
  throw lastError
}
