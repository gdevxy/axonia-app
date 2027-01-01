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

import { useAcceptInvite, useInvitePreview } from "../api/use-invites";
import { invitePath, type JoinedByInvite } from "../domain/invite";
import { CommunityCardHeader } from "./CommunityCardHeader";
import { openHub } from "./enter-hub";
import {
  acceptErrorMessage,
  DEAD_LINK,
  invitationLine,
  placeOf,
} from "./invite-copy";
import { isAlreadyMemberError, standsInLostOrganization } from "./join-refusal";

/** Where an accepted invite lands: the community it joined, or the front of where it led. */
function landingOf({ id, kind, communitySlug }: JoinedByInvite) {
  if (kind === "HUB") return { welcomedIn: id, returnTo: "/" };
  if (communitySlug === null) return { welcomedIn: null, returnTo: "/" };
  return {
    welcomedIn: communitySlug,
    returnTo: `/communities/${communitySlug}`,
  };
}

/**
 * The invite landing (axonia.dev/invite/<code>): a valid code is the sanctioned
 * reveal, so this renders a private community's card, or a company's name, to anyone holding the
 * link, logged-out included. Dead codes collapse to one neutral message that leaks nothing.
 */
export function InvitePage({
  code,
  community,
}: Readonly<{ code: string; community?: string | undefined }>) {
  const address = { code, community };
  const path = invitePath(address);
  const { data: invite, isPending, error } = useInvitePreview(address);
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
        <PreviewTitle>{DEAD_LINK}</PreviewTitle>
        <Link className={buttonClass("outline")} to="/">
          Go to axonia
        </Link>
      </PreviewFrame>
    );
  }

  // A link naming no community of the company leads to the company alone.
  const named = invite.communityName === null ? undefined : community;

  // Defined here (not in InviteCallToAction) so the 409 fallback can re-enter with
  // the invite's own id directly, the same enterOrganization round-trip HubPreviewPage's
  // onJoin uses for the mirror "already a member" case.
  const onAccept = () => {
    setAcceptError(undefined);
    accept(address, {
      onSuccess: (joined) => {
        const { welcomedIn, returnTo } = landingOf(joined);
        if (welcomedIn !== null) handOffCeremony("welcome", welcomedIn);
        enterOrganization(auth, joined.id, returnTo);
      },
      onError: (cause) => {
        // Already a member: the desired end state holds - just go in.
        if (isAlreadyMemberError(cause)) {
          const { returnTo } = landingOf({
            ...invite,
            communitySlug: named ?? null,
          });
          enterOrganization(auth, invite.id, returnTo);
          return;
        }
        if (standsInLostOrganization(cause)) {
          exitOrganization(auth, path);
          return;
        }
        setAcceptError(acceptErrorMessage(cause));
      },
    });
  };

  return (
    <PreviewFrame>
      <p className="text-muted-foreground text-lg">{invitationLine(invite)}</p>
      <CommunityCardHeader
        name={invite.name}
        tagline={invite.tagline}
        badgeUrl={invite.badgeUrl ?? null}
        accentColor={invite.accentColor ?? null}
        memberCount={invite.memberCount}
      />
      {invite.communityName !== null && (
        <p className="text-muted-foreground text-lg">
          Community:{" "}
          <span className="text-foreground font-semibold">
            {invite.communityName}
          </span>
        </p>
      )}
      <InviteCallToAction
        standing={standingOf(isMember, named !== undefined)}
        place={placeOf(invite)}
        isAccepting={isAccepting}
        onAccept={onAccept}
        onEnter={() => openHub(auth, navigate, invite.id)}
        onSignIn={() => void auth.signinRedirect({ state: { returnTo: path } })}
      />
      {acceptError !== undefined && (
        <p role="alert" className="text-danger-ink text-base">
          {acceptError}
        </p>
      )}
    </PreviewFrame>
  );
}

type Standing = "outside" | "member" | "colleague";

/** A colleague is in the company already, and may still join the community the link names. */
function standingOf(isMember: boolean, namesCommunity: boolean): Standing {
  if (!isMember) return "outside";
  return namesCommunity ? "colleague" : "member";
}

interface CallToActionProps {
  standing: Standing;
  place: string;
  isAccepting: boolean;
  onAccept: () => void;
  onEnter: () => void;
  onSignIn: () => void;
}

function InviteCallToAction({
  standing,
  place,
  isAccepting,
  onAccept,
  onEnter,
  onSignIn,
}: Readonly<CallToActionProps>) {
  const auth = useAuth();
  if (standing === "member") {
    return (
      <Button size="lg" onPress={onEnter}>
        Enter this {place}
      </Button>
    );
  }
  if (auth.isAuthenticated) {
    return (
      <Button size="lg" onPress={onAccept} isDisabled={isAccepting}>
        {standing === "colleague" ? "Join this community" : "Accept invitation"}
      </Button>
    );
  }
  return (
    <Button size="lg" onPress={onSignIn}>
      Sign in with Google/GitHub to join
    </Button>
  );
}
