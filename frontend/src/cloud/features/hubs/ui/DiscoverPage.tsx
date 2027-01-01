import { useEffect, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";

import { enterOrganization } from "@/auth/enter-organization";
import { useAuth } from "@/auth/session";
import { CoffeeCard } from "@/cloud/features/coffee/ui/CoffeeCard";
import { NerveVeil } from "@/components/nerve/NerveVeil";
import { useRingBackdrop } from "@/components/nerve/use-nerve";
import { EmptyState } from "@/components/patterns/EmptyState";
import { notifyError } from "@/components/ui/notice-queue";
import { SearchField } from "@/components/ui/SearchField";
import { Skeleton } from "@/components/ui/Skeleton";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import type { MyOrganization } from "@/features/admin/domain/my-organization";
import { handOffCeremony } from "@/features/community/api/ceremony-handoff";
import { preloadHeroCeremony } from "@/features/community/ui/ceremony/lazy-ceremonies";
import { cn } from "@/lib/cn";

import { useHubDirectory } from "../api/use-hub-directory";
import { useJoinHub } from "../api/use-join-hub";
import type { PublicHubSummary } from "../domain/hub";
import {
  CommunitySpotlight,
  CreateHeroSpotlight,
  type SpotlightItem,
} from "./CommunitySpotlight";
import { CreateHubDialog } from "./CreateHubDialog";
import { openHub } from "./enter-hub";
import { HubCard } from "./HubCard";
import {
  isAlreadyMemberError,
  joinErrorMessage,
  standsInLostOrganization,
} from "./join-refusal";
import { LobbyTopbar } from "./LobbyTopbar";
import { START_PARAM } from "./start-param";

/** The ring ends where the list of communities begins: no row lies on its light. */
const ON_GROUND =
  "bg-[linear-gradient(180deg,transparent,var(--background)_4rem)]";
const SPOTLIGHT =
  "w-full px-5 pt-[48svh] undrawn:max-lg:pt-10 pb-10 sm:px-[5vw] lg:max-w-[50vw] lg:pt-[9svh] lg:pb-24";

/**
 * The lobby: the one org-less page. A community spotlight (featured public
 * communities for a newcomer, "jump back in" for a member passing through,
 * a create hero in an empty world), the searchable public gallery below it,
 * and creation always one click away in the topbar. Searching collapses the
 * spotlight: search means "I know what I want".
 */
export function DiscoverPage() {
  const [query, setQuery] = useState("");
  const [searchParams, setSearchParams] = useSearchParams();
  const [creating, setCreating] = useState(searchParams.has(START_PARAM));
  const setCreatingAndForget = (open: boolean) => {
    setCreating(open);
    if (!open && searchParams.has(START_PARAM)) {
      setSearchParams({}, { replace: true });
    }
  };
  const { data: hubs, isPending, isError } = useHubDirectory(query);
  const { data: organizations } = useMyOrganizations();
  const { mutate: join, isPending: isJoining } = useJoinHub();
  const auth = useAuth();
  const navigate = useNavigate();
  useEffect(preloadHeroCeremony, []);
  useRingBackdrop();

  const joinedIds = new Set((organizations ?? []).map((org) => org.id));
  const onJoin = (id: string) =>
    join(id, {
      onSuccess: (hub) => {
        handOffCeremony("welcome", hub.id);
        enterOrganization(auth, hub.id);
      },
      onError: (cause) => {
        if (isAlreadyMemberError(cause)) {
          enterOrganization(auth, id);
          return;
        }
        // The ended screen or a sign-in replaces this page, and a notice would outlive it.
        if (!standsInLostOrganization(cause))
          notifyError(joinErrorMessage(cause));
      },
    });
  const onOpen = (id: string) => openHub(auth, navigate, id);
  const searching = query.trim() !== "";
  const spotlit = !searching && !isError;

  return (
    <div className="flex min-h-full flex-col">
      <NerveVeil side="under" />
      <div
        aria-hidden
        className={cn(
          "bg-background pointer-events-none fixed inset-0 -z-10 transition-opacity duration-500",
          spotlit && "opacity-0",
        )}
      />
      <LobbyTopbar onCreate={() => setCreating(true)} />
      <main className="flex w-full flex-1 flex-col">
        {/* The spotlight's h2 leads visually; this keeps the heading outline sane. */}
        <h1 className="sr-only">Discover communities</h1>
        {spotlit && (
          <div className={SPOTLIGHT}>
            <LobbySpotlight
              organizations={organizations}
              hubs={hubs}
              isJoining={isJoining}
              onJoin={onJoin}
              onOpen={onOpen}
              onCreate={() => setCreating(true)}
            />
          </div>
        )}
        <section
          className={cn(
            "flex flex-1 flex-col gap-6 px-5 pt-16 pb-12 sm:px-[5vw]",
            ON_GROUND,
          )}
        >
          <h2 className="font-display text-3xl font-semibold tracking-[-0.035em] md:text-4xl">
            Public communities
          </h2>
          <SearchField
            label="Search communities"
            value={query}
            onChange={setQuery}
            placeholder="Search communities"
            className="w-full max-w-xl"
          />
          <Gallery
            hubs={hubs}
            isPending={isPending}
            isError={isError}
            searching={searching}
            query={query}
            joinedIds={joinedIds}
            onJoin={onJoin}
            onOpen={onOpen}
            isJoining={isJoining}
          />
          {!searching && !isPending && (
            <CoffeeCard isMember={joinedIds.size > 0} />
          )}
        </section>
      </main>
      <CreateHubDialog isOpen={creating} onOpenChange={setCreatingAndForget} />
    </div>
  );
}

/** Picks the spotlight flavour: member → jump back in; newcomer → featured; empty world → create hero. */
function LobbySpotlight({
  organizations,
  hubs,
  isJoining,
  onJoin,
  onOpen,
  onCreate,
}: Readonly<{
  organizations: ReadonlyArray<MyOrganization> | undefined;
  hubs: ReadonlyArray<PublicHubSummary> | undefined;
  isJoining: boolean;
  onJoin: (id: string) => void;
  onOpen: (id: string) => void;
  onCreate: () => void;
}>) {
  if (organizations === undefined || hubs === undefined) {
    return <Skeleton className="h-72 w-full max-w-xl" />;
  }
  if (organizations.length > 0) {
    return (
      <CommunitySpotlight
        eyebrow="Jump back in"
        items={organizations.map(toSpotlightItem)}
        ctaLabel="Open"
        onCta={onOpen}
        isCtaPending={false}
        withPreviewLinks={false}
      />
    );
  }
  if (hubs.length > 0) {
    return (
      <CommunitySpotlight
        eyebrow="Featured community"
        items={byReach(hubs)}
        ctaLabel="Join in one click"
        onCta={onJoin}
        isCtaPending={isJoining}
        withPreviewLinks
      />
    );
  }
  return <CreateHeroSpotlight onCreate={onCreate} />;
}

function toSpotlightItem(org: MyOrganization): SpotlightItem {
  return {
    id: org.id,
    address: null,
    name: org.name,
    tagline: null,
    memberCount: null,
    badgeUrl: org.badgeUrl ?? null,
    accentColor: org.accentColor ?? null,
  };
}

/** Featured order: the community with the most members leads. */
function byReach(hubs: ReadonlyArray<PublicHubSummary>): SpotlightItem[] {
  return [...hubs]
    .sort((a, b) => b.memberCount - a.memberCount)
    .map((hub) => ({
      id: hub.id,
      address: hub.address,
      name: hub.name,
      tagline: hub.tagline,
      memberCount: hub.memberCount,
      badgeUrl: hub.badgeUrl ?? null,
      accentColor: hub.accentColor ?? null,
    }));
}

function Gallery({
  hubs,
  isPending,
  isError,
  searching,
  query,
  joinedIds,
  onJoin,
  onOpen,
  isJoining,
}: Readonly<{
  hubs: ReadonlyArray<PublicHubSummary> | undefined;
  isPending: boolean;
  isError: boolean;
  searching: boolean;
  query: string;
  joinedIds: ReadonlySet<string>;
  onJoin: (id: string) => void;
  onOpen: (id: string) => void;
  isJoining: boolean;
}>) {
  if (isPending) {
    return (
      <div className="grid grid-cols-1 gap-x-14 lg:grid-cols-2">
        <Skeleton className="my-3 h-20 w-full" />
        <Skeleton className="my-3 h-20 w-full" />
        <Skeleton className="my-3 h-20 w-full" />
        <Skeleton className="my-3 h-20 w-full" />
      </div>
    );
  }
  if (isError) {
    return (
      <p role="alert" className="text-danger-ink text-base">
        Could not load the directory.
      </p>
    );
  }
  if (hubs === undefined) return null;
  if (hubs.length === 0) {
    return searching ? (
      <EmptyState
        title="No public communities found"
        description={`No public communities match “${query}”.`}
      />
    ) : (
      <EmptyState
        title="No public communities yet"
        description="Public communities appear here once started."
      />
    );
  }
  return (
    <div className="grid grid-cols-1 gap-x-14 lg:grid-cols-2">
      {hubs.map((hub) => (
        <HubCard
          key={hub.id}
          hub={hub}
          joined={joinedIds.has(hub.id)}
          onJoin={onJoin}
          onOpen={onOpen}
          isJoining={isJoining}
        />
      ))}
    </div>
  );
}
