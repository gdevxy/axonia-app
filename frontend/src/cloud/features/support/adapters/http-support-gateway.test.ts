/**
 * @vitest-environment jsdom
 *
 * The domain and adapter suites run under plain Node, because ADR-0002 keeps them
 * framework-free. This one is an exception: it reports the current path and the user agent alongside a support request,
 * and there is no such address without a document.
 */
import { beforeEach, describe, expect, it, vi } from "vitest";

import { jsonResponse, urlOf } from "@/test/fetch";

import type { ReportDraft } from "../domain/report";
import { classifySubmitError } from "../domain/report";
import { httpSupportGateway } from "./http-support-gateway";

const STUBBED_PATH = "/c/rust-practitioners";
const STUBBED_USER_AGENT = "TestBrowser/1.0";

function mockFetchOk() {
  return vi
    .spyOn(globalThis, "fetch")
    .mockResolvedValue(jsonResponse({ reference: "AX-000000" }, 201));
}

beforeEach(() => {
  vi.restoreAllMocks();
  window.history.pushState({}, "", STUBBED_PATH);
  vi.spyOn(window.navigator, "userAgent", "get").mockReturnValue(
    STUBBED_USER_AGENT,
  );
});

function bodyOf(
  call: Parameters<typeof fetch> | undefined,
): Record<string, unknown> {
  const init = call?.[1];
  return JSON.parse(init?.body as string) as Record<string, unknown>;
}

function sortedKeysOf(body: Record<string, unknown>): string[] {
  return Object.keys(body).sort((a, b) => a.localeCompare(b));
}

const incident: ReportDraft = {
  category: "INCIDENT",
  blocking: "CRITICAL",
  summary: "Publish blanks the page",
  detail: "I clicked Publish and it went blank.",
};

describe("httpSupportGateway", () => {
  it("POSTs to the reports endpoint", async () => {
    const spy = mockFetchOk();

    await httpSupportGateway.submitReport(incident);

    const [url, init] = spy.mock.calls[0] ?? [];
    expect(urlOf(url)).toContain("/axonia/support/reports");
    expect(init?.method).toBe("POST");
  });

  // Exercises the real apiFetch, not a stub of it: apiFetch already sets its own
  // content-type header, and a gateway that also passed one produced two distinct
  // keys on the plain init object. Both survive into the Headers constructor,
  // which appends rather than replaces, so Spring saw "application/json,
  // application/json" and answered 415 before the controller ever ran. Mocking
  // apiFetch itself could never have caught that, since the merge never happened.
  it("sends content-type exactly once, with no repetition", async () => {
    const spy = mockFetchOk();

    await httpSupportGateway.submitReport(incident);

    const init = spy.mock.calls[0]?.[1];
    const headers = new Headers(init?.headers);
    expect(headers.get("content-type")).toBe("application/json");
  });

  // The key set, not just each key's presence: a stray field spread into the body
  // would pass a presence check silently, which is exactly what this guards against.
  it("sends exactly the six incident fields, nothing more", async () => {
    const spy = mockFetchOk();

    await httpSupportGateway.submitReport(incident);

    const body = bodyOf(spy.mock.calls[0]);
    expect(sortedKeysOf(body)).toEqual([
      "blocking",
      "browser",
      "category",
      "detail",
      "page",
      "summary",
    ]);
    expect(body.page).toBe(STUBBED_PATH);
    expect(body.browser).toBe(STUBBED_USER_AGENT);
  });

  // An enhancement carries no blocking key at all: JSON.stringify drops an
  // undefined-valued key, so the honest body here has five keys, not six.
  it("sends exactly the five enhancement fields, no blocking key", async () => {
    const spy = mockFetchOk();
    const enhancement: ReportDraft = {
      category: "ENHANCEMENT",
      summary: "Add dark mode",
      detail: "It would help at night.",
    };

    await httpSupportGateway.submitReport(enhancement);

    const body = bodyOf(spy.mock.calls[0]);
    expect(sortedKeysOf(body)).toEqual([
      "browser",
      "category",
      "detail",
      "page",
      "summary",
    ]);
    expect(body.page).toBe(STUBBED_PATH);
    expect(body.browser).toBe(STUBBED_USER_AGENT);
  });

  // SupportControllerTest proves the backend emits $.code, and report.test.ts proves
  // classifySubmitError reads ApiError.code, but nothing else executes the join between
  // them: a real ProblemDetail body flowing through readProblem in api-client.ts into the
  // ApiError that classifySubmitError actually receives. This is exactly the shape of the
  // Content-Type bug above - two correct beliefs about a join nobody ran.
  it("classifies a real 502 ProblemDetail body as undeliverable, through readProblem and classifySubmitError", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse(
        {
          type: "about:blank",
          title: "Bad Gateway",
          status: 502,
          detail: "The report could not be handed to the mail transport.",
          code: "REPORT_UNDELIVERABLE",
        },
        502,
      ),
    );

    const error = await httpSupportGateway
      .submitReport(incident)
      .catch((caught: unknown) => caught);

    expect(classifySubmitError(error)).toBe("undeliverable");
  });

  it("classifies a real 429 ProblemDetail body as rate_limited, through readProblem and classifySubmitError", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse(
        {
          type: "about:blank",
          title: "Too Many Requests",
          status: 429,
          detail: "That is a lot of reports in one hour.",
          code: "REPORT_RATE_LIMITED",
        },
        429,
      ),
    );

    const error = await httpSupportGateway
      .submitReport(incident)
      .catch((caught: unknown) => caught);

    expect(classifySubmitError(error)).toBe("rate_limited");
  });
});
