import { apiFetch, apiFetchVoid } from "@/lib/api-client";

import type { SessionsGateway } from "../domain/sessions-gateway";
import { parseSignedInSessions } from "../domain/signed-in-session";

const SESSIONS = "/axonia/me/sessions";

export const httpSessionsGateway: SessionsGateway = {
  async signedInSessions() {
    const data = await apiFetch<unknown>(SESSIONS);
    return parseSignedInSessions(data);
  },

  // A bare array, not a paged envelope, and a 204 for both deletes - hence apiFetchVoid,
  // which never asks for a body the backend does not send.
  async endSignedInSession(id: string) {
    await apiFetchVoid(`${SESSIONS}/${encodeURIComponent(id)}`, {
      method: "DELETE",
    });
  },

  async endAllSignedInSessions() {
    await apiFetchVoid(SESSIONS, { method: "DELETE" });
  },
};
