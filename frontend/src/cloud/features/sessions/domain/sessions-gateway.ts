import type { SignedInSession } from "./signed-in-session";

export interface SessionsGateway {
  /** The caller's own signed-in sessions, most recently seen first. */
  signedInSessions(): Promise<SignedInSession[]>;
  /** Ends one of the caller's own sessions; the backend 404s any other member's. */
  endSignedInSession(id: string): Promise<void>;
  /** Ends every session the caller has open, the one making this call included. */
  endAllSignedInSessions(): Promise<void>;
}
