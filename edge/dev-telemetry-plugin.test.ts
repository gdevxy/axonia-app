import type { IncomingMessage, ServerResponse } from "node:http";
import { describe, expect, it, vi } from "vitest";

import { devTelemetryMiddleware } from "./dev-telemetry-plugin.ts";

interface Answer {
  statusCode: number;
  ended: boolean;
  forwarded: boolean;
}

const call = (method: string, url: string): Answer => {
  const request = { method, url, resume: vi.fn() } as unknown as IncomingMessage;
  const answer: Answer = { statusCode: 200, ended: false, forwarded: false };
  const response = {
    set statusCode(code: number) {
      answer.statusCode = code;
    },
    end: () => {
      answer.ended = true;
    },
  } as unknown as ServerResponse;
  devTelemetryMiddleware()(request, response, () => {
    answer.forwarded = true;
  });
  return answer;
};

describe("devTelemetryMiddleware", () => {
  it("accepts a beacon with no content, as the Worker does without a collector", () => {
    expect(call("POST", "/telemetry")).toEqual({
      statusCode: 204,
      ended: true,
      forwarded: false,
    });
  });

  it("refuses anything but a POST, as the Worker does", () => {
    expect(call("GET", "/telemetry?x=1")).toEqual({
      statusCode: 405,
      ended: true,
      forwarded: false,
    });
  });

  it("leaves every other path to the dev server", () => {
    expect(call("POST", "/telemetry-report")).toEqual({
      statusCode: 200,
      ended: false,
      forwarded: true,
    });
  });
});
