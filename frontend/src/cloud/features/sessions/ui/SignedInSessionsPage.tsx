import { useState } from "react";

import { endSession } from "@/auth/core/session-client";
import {
  useEndAllSignedInSessions,
  useEndSignedInSession,
  useSignedInSessions,
} from "@/cloud/features/sessions/api/use-signed-in-sessions";
import type { SignedInSession } from "@/cloud/features/sessions/domain/signed-in-session";
import {
  sessionAddress,
  sessionDevice,
} from "@/cloud/features/sessions/domain/signed-in-session";
import type { EndIntent } from "@/cloud/features/sessions/ui/EndSessionsDialog";
import { EndSessionsDialog } from "@/cloud/features/sessions/ui/EndSessionsDialog";
import { SignedInSessionRow } from "@/cloud/features/sessions/ui/SignedInSessionRow";
import { EmptyState } from "@/components/patterns/EmptyState";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageHeader } from "@/components/patterns/PageHeader";
import { Button } from "@/components/ui/Button";
import { failedToLoad, type RetryableRead } from "@/lib/failed-to-load";
import { useNow } from "@/lib/use-wake-at";

interface SessionsSectionProps {
  isLoading: boolean;
  failure: RetryableRead | undefined;
  sessions: SignedInSession[];
  now: Date;
  onEnd: (session: SignedInSession) => void;
}

function SessionsSection({
  isLoading,
  failure,
  sessions,
  now,
  onEnd,
}: Readonly<SessionsSectionProps>) {
  if (failure !== undefined) {
    return (
      <LoadFailed
        inline
        message="Could not load the sessions."
        query={failure}
      />
    );
  }
  if (isLoading) {
    return <p className="text-muted-foreground text-sm">Loading…</p>;
  }
  if (sessions.length === 0) {
    return <EmptyState title="No open sessions" />;
  }
  return (
    <ul className="border-border flex flex-col border-b">
      {sessions.map((session) => (
        <SignedInSessionRow
          key={session.id}
          session={session}
          now={now}
          onEnd={onEnd}
        />
      ))}
    </ul>
  );
}

/** The sessions a member has open, and the two ways to end them. */
export function SignedInSessionsPage() {
  const signedIn = useSignedInSessions();
  const { data, isLoading } = signedIn;
  const endOne = useEndSignedInSession();
  const endAll = useEndAllSignedInSessions();
  // `intent` outlives `confirming` deliberately: the dialog fades out, so clearing the intent on
  // close would empty the panel mid-animation. Nothing reads `intent` unless the dialog is open.
  const [intent, setIntent] = useState<EndIntent | null>(null);
  const [confirming, setConfirming] = useState(false);
  const [leaving, setLeaving] = useState(false);

  const sessions = data ?? [];
  const now = useNow();
  const active = intent?.kind === "all" ? endAll : endOne;

  function begin(next: EndIntent) {
    endOne.reset();
    endAll.reset();
    setIntent(next);
    setConfirming(true);
  }

  function beginRow(session: SignedInSession) {
    begin(
      session.current
        ? { kind: "current", id: session.id }
        : {
            kind: "one",
            id: session.id,
            device: sessionDevice(session),
            address: sessionAddress(session),
          },
    );
  }

  /**
   * Ends the session in both halves it lives in, and holds the dialog open over the round trip.
   *
   * The mutation ends it at the identity provider; the edge is still holding a sealed cookie this
   * browser would go on spending until its own refresh was refused, so the tab would keep working
   * for minutes after the page said the session was over. `endSession` clears that cookie and
   * leaves for the sign-out URL, and `leaving` keeps the confirmation on screen and its buttons
   * disabled until it does: on a slow connection the alternative is a page that looks signed in
   * and still works, with a second click free to spend another revoke against the budget.
   */
  function signOutThisBrowser() {
    setLeaving(true);
    // `endSession` catches its own failures and always navigates, so this arm is unreachable
    // today. It guards the one state this page must never get stuck in: a rejection with no
    // handler would leave the confirmation open with both buttons disabled and no way out, and
    // that would arrive as a future edit to `endSession`, not as a change here.
    endSession().catch(() => setLeaving(false));
  }

  function confirm() {
    if (intent === null) return;
    if (intent.kind === "all") {
      endAll.mutate(undefined, { onSuccess: signOutThisBrowser });
      return;
    }
    const endsThisBrowser = intent.kind === "current";
    endOne.mutate(intent.id, {
      onSuccess: () => {
        if (endsThisBrowser) {
          signOutThisBrowser();
          return;
        }
        setConfirming(false);
      },
    });
  }

  return (
    <section className="flex flex-col gap-8">
      <PageHeader
        title="Signed-in sessions"
        action={
          <Button
            variant="danger-outline"
            onPress={() => begin({ kind: "all" })}
            isDisabled={sessions.length === 0}
          >
            Sign out everywhere
          </Button>
        }
      />

      <SessionsSection
        isLoading={isLoading}
        failure={failedToLoad(signedIn) ? signedIn : undefined}
        sessions={sessions}
        now={now}
        onEnd={beginRow}
      />

      <EndSessionsDialog
        intent={intent}
        isOpen={confirming}
        isPending={active.isPending || leaving}
        error={active.error}
        onCancel={() => setConfirming(false)}
        onConfirm={confirm}
      />
    </section>
  );
}
