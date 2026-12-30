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

import { useHubPreview } from "../api/use-hub-preview";
import { useJoinHub } from "../api/use-join-hub";
import { CommunityCardHeader } from "./CommunityCardHeader";
import { openHub } from "./enter-hub";
import { isMembershipEnded, joinErrorMessage } from "./join-refusal";

/**
 * The shareable public face of a hub (axonia.dev/c/<address>) — public metadata only,
 * never content. Renders to logged-out visitors: this page IS the funnel. Members
 * landing here are recognized and offered Enter instead of Join.
 */
export function HubPreviewPage({ address }: Readonly<{ address: string }>) {
  const { data: hub, isPending, error } = useHubPreview(address);
  const auth = useAuth();
  const navigate = useNavigate();
  const { mutate: join, isPending: isJoining } = useJoinHub();
  const [joinError, setJoinError] = useState<string | undefined>(undefined);
  useEffect(preloadHeroCeremony, []);
  // A member landing on their own hub's shareable link gets Enter, not Join.
  const { data: organizations } = useMyOrganizations({
    enabled: auth.isAuthenticated,
  });

  useEffect(() => {
    document.title = hub === undefined ? "axonia" : `${hub.name}: axonia`;
  }, [hub]);

  if (isPending) {
    return (
      <PreviewFrame>
        <p className="text-muted-foreground text-lg">Loading…</p>
      </PreviewFrame>
    );
  }
  // The error wins over stale data: a refetch (e.g. after a join invalidates
  // hubKeys.all) can fail with the previous snapshot still cached — say the hub
  // just turned private — and must not keep showing the outdated public view.
  // Past this guard and the pending one, TanStack's discriminated result type
  // guarantees `hub` is defined, so no further undefined check is needed.
  if (error !== null) {
    return (
      <PreviewFrame>
        <PreviewTitle>
          This community doesn&apos;t exist or is private.
        </PreviewTitle>
        <Link to="/" className={buttonClass("outline")}>
          Go to axonia
        </Link>
      </PreviewFrame>
    );
  }

  const isMember = (organizations ?? []).some((org) => org.id === hub.id);

  const onJoin = () => {
    setJoinError(undefined);
    join(hub.id, {
      onSuccess: (joined) => {
        handOffCeremony("welcome", joined.id);
        enterOrganization(auth, joined.id);
      },
      onError: (cause) => {
        // Already a member: the desired end state holds — just go in.
        if (cause instanceof ApiError && cause.status === 409) {
          enterOrganization(auth, hub.id);
          return;
        }
        if (isMembershipEnded(cause)) {
          exitOrganization(auth, `/c/${address}`);
          return;
        }
        setJoinError(joinErrorMessage(cause));
      },
    });
  };

  const onSignIn = () =>
    void auth.signinRedirect({ state: { returnTo: `/c/${address}` } });

  const callToAction = () => {
    if (isMember) {
      return (
        <Button size="lg" onPress={() => openHub(auth, navigate, hub.id)}>
          Enter this community
        </Button>
      );
    }
    if (auth.isAuthenticated) {
      return (
        <Button size="lg" onPress={onJoin} isDisabled={isJoining}>
          Join this community
        </Button>
      );
    }
    return (
      <Button size="lg" onPress={onSignIn}>
        Sign in with Google/GitHub to join
      </Button>
    );
  };

  return (
    <PreviewFrame>
      <CommunityCardHeader
        name={hub.name}
        tagline={hub.tagline}
        badgeUrl={hub.badgeUrl ?? null}
        accentColor={hub.accentColor ?? null}
        memberCount={hub.memberCount}
      />
      {callToAction()}
      {joinError !== undefined && (
        <p role="alert" className="text-danger-ink text-base">
          {joinError}
        </p>
      )}
    </PreviewFrame>
  );
}
