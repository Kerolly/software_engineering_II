export type CodeToken = { text: string; kind?: 'keyword' | 'function' | 'number' }

// Keywords, whole numbers, and a name followed by "(" (a function). Enough for the short samples on the landing page.
const PATTERN = /\b(def|for|in|if|return)\b|\b(\d+)\b|\b([A-Za-z_]\w*)(?=\()/g

/**
 * Splits a piece of Python into tokens for colouring. It also works on half-typed code,
 * which the "How it works" picture needs while it "types" the solution.
 */
export function highlightPython(code: string): CodeToken[] {
  const tokens: CodeToken[] = []
  let last = 0

  for (const match of code.matchAll(PATTERN)) {
    const start = match.index
    if (start > last) tokens.push({ text: code.slice(last, start) })
    const kind = match[1] ? 'keyword' : match[2] ? 'number' : 'function'
    tokens.push({ text: match[0], kind })
    last = start + match[0].length
  }

  if (last < code.length) tokens.push({ text: code.slice(last) })
  return tokens
}
