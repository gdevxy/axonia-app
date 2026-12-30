import { ConfirmActionDialog } from "@/components/patterns/ConfirmActionDialog";
import { ApiError } from "@/lib/api-client";

/**
 * What the member asked to end.
 *
 * `current` is a kind of its own rather than a flag on `one` because the consequence is
 * different in kind, not in degree: ending the row this very page is being served through signs
 * this browser out on the spot, and a dialog reading "the session ends" would understate that
 * badly enough for a member to click it by accident.
 *
 * `device` and `address` are both nullable because either can be missing: the identity provider
 * is free to record no address, and axonia records a device only for a session it has served a
 * request for. The body names the session by both facts when both are known, since this
 * confirmation's whole job is verifying the right session before a destructive act, and by
 * nothing at all when it has neither, since "The Device not recorded session ends" would be
 * worse than a body that never names it.
 */
export type EndIntent =
  | { kind: "one"; id: string; device: string | null; address: string | null }
  | { kind: "current"; id: string }
  | { kind: "all" };

interface DialogCopy {
  title: string;
  body: string;
  confirm: string;
}

const NOTHING_PENDING: DialogCopy = { title: "", body: "", confirm: "" };

function whichSession(intent: {
  device: string | null;
  address: string | null;
}): string {
  if (intent.device !== null && intent.address !== null)
    return `The ${intent.device} session from ${intent.address}`;
  if (intent.device !== null) return `The ${intent.device} session`;
  if (intent.address !== null) return `The session from ${intent.address}`;
  return "The session";
}

/**
 * Ending a session ends it at the identity provider, which is not the same as the other browser
 * noticing: that browser holds an edge cookie that keeps opening pages until its next refresh is
 * refused. So the copy promises the session, never the screen, and only the browser signed out
 * from here is described as signed out now.
 *
 * A session is named by the device axonia observed it from, and never by a place: an address is
 * an address, and no part of this page claims to know where it is.
 */
function dialogCopy(intent: EndIntent): DialogCopy {
  if (intent.kind === "one") {
    return {
      title: "End this session?",
      body: `${whichSession(intent)} ends and cannot be resumed. A page left open in that browser may keep working for a few more minutes.`,
      confirm: "End",
    };
  }
  if (intent.kind === "current") {
    return {
      title: "End the current session?",
      body: "This is the session in use right now. Ending it signs this browser out and returns it to the sign-in page.",
      confirm: "Sign out",
    };
  }
  return {
    title: "Sign out everywhere?",
    body: "Every session ends, the current one included, so this browser returns to the sign-in page. A page left open in another browser may keep working for a few more minutes.",
    confirm: "Sign out",
  };
}

/** The only refusal worth its own words: the backend allows sixty revokes a minute per address.
 *  A 404 never reaches here - the mutation treats an already-gone session as the answer asked
 *  for rather than as a failure. */
function errorMessage(error: Error, intent: EndIntent): string {
  if (error instanceof ApiError && error.status === 429) {
    return "Too many attempts in a short time. Wait a minute, then try again.";
  }
  return intent.kind === "all"
    ? "Could not end the sessions. Try again."
    : "Could not end the session. Try again.";
}

/**
 * `intent` and `isOpen` are separate on purpose, and the caller keeps the intent alive after
 * closing: the panel fades out rather than disappearing, so a body cleared the instant the
 * dialog closed would collapse it to an empty box on the way out.
 */
export function EndSessionsDialog({
  intent,
  isOpen,
  isPending,
  error,
  onCancel,
  onConfirm,
}: Readonly<{
  intent: EndIntent | null;
  isOpen: boolean;
  isPending: boolean;
  error: Error | null;
  onCancel: () => void;
  onConfirm: () => void;
}>) {
  const copy = intent === null ? NOTHING_PENDING : dialogCopy(intent);
  const refusal =
    intent === null || error === null ? null : errorMessage(error, intent);
  return (
    <ConfirmActionDialog
      isOpen={isOpen}
      title={copy.title}
      body={copy.body}
      error={refusal}
      confirmLabel={copy.confirm}
      isPending={isPending}
      onCancel={onCancel}
      onConfirm={onConfirm}
    />
  );
}
