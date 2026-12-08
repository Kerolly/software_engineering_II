// The contract between the backend and the grader (docs/design/grader.md, section 2).

export type TestStatus =
  | "PASSED"
  | "WRONG_ANSWER"
  | "RUNTIME_ERROR"
  | "TIME_LIMIT_EXCEEDED"
  | "NOT_EXECUTED";

export interface ErrorInfo {
  type: string;
  message: string;
  /** A line of the user's code, or null. */
  line: number | null;
}

/** Plain JSON, as it comes from JSON.parse. */
export type Json = null | boolean | number | string | Json[] | { [key: string]: Json };

export interface TestCase {
  index: number;
  args: Json[];
  expected: Json;
}

export interface GradeRequest {
  requestId: string;
  language: "PYTHON";
  entryPoint: string;
  code: string;
  tests: TestCase[];
}

export interface TestResult {
  index: number;
  status: TestStatus;
  actualOutput: Json;
  stdout: string;
  error: ErrorInfo | null;
  runtimeMs: number;
}

export interface GradeResponse {
  requestId: string;
  outcome: "COMPLETED" | "COMPILE_ERROR";
  compileError: ErrorInfo | null;
  tests: TestResult[];
  runtime: { deno: string; pyodide: string; python: string };
}
