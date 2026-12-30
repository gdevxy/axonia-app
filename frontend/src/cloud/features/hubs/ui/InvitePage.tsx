import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";

import { enterOrganization } from "@/auth/enter-organization";
import { exitOrganization } from "@/auth/exit-organization";
import { useAuth } from "@/auth/session";
import { PreviewFrame, PreviewTitle } from "@/components/patterns/PreviewFrame";
import { Button, buttonClass } from "@/components/ui/Button";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import { handOffCeremony } from "@/features/community/api/ceremony-handoff";
import { preloadHeroCeremony } from "@/features/community/ui/ceremony/lazy-ceremonies";
import { ApiError } from "@/lib/api-client";

import { useAcceptInvite, useInvitePreview } from "../api/use-invites";
import { CommunityCardHeader } from "./CommunityCardHeader";
import { openHub } from "./enter-hub";
import { isMembershipEnded, joinErrorMessage } from "./join-refusal";

// Kept outside the component (CommunityMenu's eslint-complexity idiom): the
// nullish inviter fold stays out of InvitePage's own branch count.
function invitationLine(inviterName: string | null): string {
  return inviterName === null
    ? "An invitation to join this community"
    : `Invitation from ${inviterName} to join this community`;
}

// Kept outside the component (CommunityMenu's eslint-complexity idiom): a 409
// only means "already a member" when the backend's code says so too - status
// alone is a backend invariant, not something this page should assume.
function isAlreadyMemberError(cause: unknown): boolean {
  if (!(cause instanceof ApiError)) return false;
  return cause.status === 409 && cause.code === "ALREADY_MEMBER";
}

// Kept outside the component (same idiom): accept is refused whenever the
// caller's own active Organization is offline, which has nothing to do with
// the - perfectly healthy - hub they are trying to join. ApiError.message is
// the backend's detail for *that* Organization, so surfacing it verbatim
// would read as an accusation against the hub's card sitting right above it.
function organizationOfflineMessage(cause: unknown): string | undefined {
  if (!(cause instanceof ApiError)) return undefined;
  if (cause.code === "organization_suspended") {
    return "This axonia account is suspended. Switch to another organization to accept this invitation.";
  }
  if (cause.code === "organization_closed") {
    return "This axonia account is closed. Switch to another organization to accept this invitation.";
  }
  return undefined;
}

/**
 * The invite landing (axonia.dev/invite/<code>): a valid code is the sanctioned
 * reveal, so this renders a private community's card to anyone holding the link,
 * logged-out included. Dead codes collapse to one neutral message that leaks nothing.
 */
export function InvitePage({ code }: Readonly<{ code: string }>) {
  const { data: invite, isPending, error } = useInvitePreview(code);
  const auth = useAuth();
  const navigate = useNavigate();
  const { mutate: accept, isPending: isAccepting } = useAcceptInvite();
  const [acceptError, setAcceptError] = useState<string | undefined>(undefined);
  useEffect(preloadHeroCeremony, []);
  const { data: organizations } = useMyOrganizations({
    enabled: auth.isAuthenticated,
  });
  const isMember =
    invite !== undefined &&
    (organizations ?? []).some((org) => org.id === invite.id);

  useEffect(() => {
    // Gated on both invite and error: a refetch-on-remount that 404s (a code
    // revoked mid-session) can leave stale `data` populated alongside a set
    // `error`, and the tab title must not out the community name while the
    // body is showing the neutral dead-link message.
    document.title =
      invite === undefined || error !== null
        ? "axonia"
        : `${invite.name}: axonia`;
  }, [invite, error]);

  if (isPending) {
    return (
      <PreviewFrame>
        <p className="text-muted-foreground text-lg">Loading…</p>
      </PreviewFrame>
    );
  }
  if (error !== null) {
    return (
      <PreviewFrame>
        <PreviewTitle>This invite link is invalid or has expired.</PreviewTitle>
        <Link className={buttonClass("outline")} to="/">
          Go to axonia
        </Link>
      </PreviewFrame>
    );
  }

  // Defined here (not in InviteCallToAction) so the 409 fallback can re-enter with
  // the invite's own id directly, the same enterOrganization round-trip HubPreviewPage's
  // onJoin uses for the mirror "already a member" case.
  const onAccept = () => {
    setAcceptError(undefined);
    accept(code, {
      onSuccess: (joined) => {
        handOffCeremony("welcome", joined.id);
        enterOrganization(auth, joined.id);
      },
      onError: (cause) => {
        // Already a member: the desired end state holds - just go in.
        if (isAlreadyMemberError(cause)) {
          enterOrganization(auth, invite.id);
          return;
        }
        if (isMembershipEnded(cause)) {
          exitOrganization(auth, `/invite/${code}`);
          return;
        }
        setAcceptError(
          organizationOfflineMessage(cause) ?? joinErrorMessage(cause),
        );
      },
    });
  };

  return (
    <PreviewFrame>
      <p className="text-muted-foreground text-lg">
        {invitationLine(invite.inviterName)}
      </p>
      <CommunityCardHeader
        name={invite.name}
        tagline={invite.tagline}
        badgeUrl={invite.badgeUrl ?? null}
        accentColor={invite.accentColor ?? null}
        memberCount={invite.memberCount}
      />
      <InviteCallToAction
        isMember={isMember}
        isAccepting={isAccepting}
        onAccept={onAccept}
        onEnter={() => openHub(auth, navigate, invite.id)}
        onSignIn={() =>
          void auth.signinRedirect({ state: { returnTo: `/invite/${code}` } })
        }
      />
      {acceptError !== undefined && (
        <p role="alert" className="text-danger-ink text-base">
          {acceptError}
        </p>
      )}
    </PreviewFrame>
  );
}

interface CallToActionProps {
  isMember: boolean;
  isAccepting: boolean;
  onAccept: () => void;
  onEnter: () => void;
  onSignIn: () => void;
}

function InviteCallToAction({
  isMember,
  isAccepting,
  onAccept,
  onEnter,
  onSignIn,
}: Readonly<CallToActionProps>) {
  const auth = useAuth();
  if (isMember) {
    return (
      <Button size="lg" onPress={onEnter}>
        Enter this community
      </Button>
    );
  }
  if (auth.isAuthenticated) {
    return (
      <Button size="lg" onPress={onAccept} isDisabled={isAccepting}>
        Accept invitation
      </Button>
    );
  }
  return (
    <Button size="lg" onPress={onSignIn}>
      Sign in with Google/GitHub to join
    </Button>
  );
}
