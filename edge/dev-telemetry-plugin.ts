// The dev-server side of POST /telemetry. Locally there is no collector, and handleTelemetry answers
// 204 without one, so this answers the same instead of letting every page log a 404. It cannot call
// handleTelemetry itself: that takes workerd's ExecutionContext, which the dev servers' Node
// typechecks do not have (see AuthEnv.reportFailure in src/auth.ts).

import type { IncomingMessage, ServerResponse } from "node:http";

/** A connect-style handler, spelled structurally: naming vite's types here would make vite a dependency of edge. */
export type DevMiddleware = (
  request: IncomingMessage,
  response: ServerResponse,
  next: (error?: unknown) => void,
) => void;

const TELEMETRY_PATH = "/telemetry";

const isTelemetryPath = (request: IncomingMessage): boolean =>
  new URL(request.url ?? "/", "http://dev.local").pathname === TELEMETRY_PATH;

export function devTelemetryMiddleware(): DevMiddleware {
  return (request: IncomingMessage, response: ServerResponse, next) => {
    if (!isTelemetryPath(request)) {
      next();
      return;
    }
    request.resume();
    response.statusCode = request.method === "POST" ? 204 : 405;
    response.end();
  };
}

/**
 * The Vite plugin the Cloud's two dev servers register, spelled structurally for the reason
 * DevMiddleware gives.
 */
export interface DevTelemetryPlugin {
  name: string;
  configureServer(server: { middlewares: { use(middleware: DevMiddleware): unknown } }): void;
}

export function devTelemetry(): DevTelemetryPlugin {
  return {
    name: "axonia-dev-telemetry",
    configureServer(server) {
      server.middlewares.use(devTelemetryMiddleware());
    },
  };
}
