import { signOut } from "@/auth/account-state";
import {
  forgetLastOrganization,
  markAutoEnterAttempted,
} from "@/auth/active-organization";
import { exitOrganization } from "@/auth/exit-organization";
import { useAuth } from "@/auth/session";
import type { OrganizationOfflineReason } from "@/auth/token";
import { PreviewFrame, PreviewTitle } from "@/components/patterns/PreviewFrame";
import { Button } from "@/components/ui/Button";
import { useEdition } from "@/edition-context";

/**
 * What a member sees when their Organization stops serving. It is a terminal state for that
 * Organization, not for the person: the active Organization rides in the startup OIDC scope and is
 * re-requested on every reload and silent renew, so without a way to drop it a member who also
 * belongs to a healthy Organization would be locked out of that one too.
 *
 * One component, three copies, because the states differ only in their words and in whether
 * waiting can help. Suspension is recoverable and somebody can explain it, so it offers a
 * retry. Closure is neither, so it says nothing about temporary and nobody to ask,
 * and the only way on is into another Organization. An ended membership is nobody's fault,
 * and leads to the lobby. An installation has one Organization, so there only signing out is left.
 */

interface Copy {
  heading: string;
  body: string;
  onward: string;
}

const COPY: Readonly<Record<OrganizationOfflineReason, Copy>> = {
  SUSPENDED: {
    heading: "This organization’s account is suspended",
    body: "This organization’s axonia account is temporarily offline. Nothing has been deleted. Contact an administrator to find out more.",
    onward: "Choose another organization",
  },
  CLOSED: {
    heading: "This organization’s account is closed",
    body: "This organization’s axonia account has been closed and its data removed. This is permanent, and there is nothing here to come back to.",
    onward: "Choose another organization",
  },
  ENDED: {
    heading: "This membership has ended",
    body: "This account no longer has access here.",
    onward: "Discover communities",
  },
};

interface OrganizationOfflineProps {
  reason: OrganizationOfflineReason;
  onRetry: () => void;
}

export function OrganizationOffline({
  reason,
  onRetry,
}: Readonly<OrganizationOfflineProps>) {
  const auth = useAuth();
  const suspended = reason === "SUSPENDED";
  const { heading, body, onward } = COPY[reason];
  const hasElsewhere = useEdition().organizationScope !== "installation";

  function moveOn() {
    // Claim the lobby's one-shot auto-enter before redirecting, or a member whose only
    // Organization is this one is sent straight back here instead of landing in the lobby.
    markAutoEnterAttempted();
    exitOrganization(auth);
  }

  return (
    <PreviewFrame fill>
      <div className="flex flex-col items-start gap-5">
        <PreviewTitle>{heading}</PreviewTitle>
        <p className="text-muted-foreground max-w-[52ch] text-lg">{body}</p>
        <div className="flex flex-wrap gap-2 pt-1">
          {/* Suspension can be undone at any moment and tells nobody. Without this a
                tab that was locked out by mistake stays locked out until somebody thinks to
                reload it, with nothing on screen suggesting they should. */}
          {suspended && (
            <Button variant="primary" onPress={onRetry}>
              Try again
            </Button>
          )}
          {hasElsewhere && (
            <Button
              variant={suspended ? "outline" : "primary"}
              onPress={moveOn}
            >
              {onward}
            </Button>
          )}
          {/* Signing out drops the stored active Organization along with everything else
                this account left behind, or the next sign-in re-requests the very scope that
                locked this member out and lands them straight back on this screen. */}
          <Button
            variant="ghost"
            onPress={() => {
              forgetLastOrganization();
              signOut(auth);
            }}
          >
            Sign out
          </Button>
        </div>
      </div>
    </PreviewFrame>
  );
}
