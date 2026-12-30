import { useParams } from "react-router-dom";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageGoesOn } from "@/components/patterns/PageGoesOn";
import { useCommunity } from "@/features/community/api/use-communities";
import { ChatChannelWarning } from "@/features/community/ui/ChatChannelWarning";
import { CommunityPulse } from "@/features/community/ui/CommunityPulse";
import { GuildTime } from "@/features/community/ui/home/GuildTime";
import { IdentityHero } from "@/features/community/ui/IdentityHero";
import { LastSession } from "@/features/community/ui/LastSession";
import { LibraryFeed } from "@/features/community/ui/LibraryFeed";
import { MostLovedFeed } from "@/features/community/ui/MostLovedFeed";
import { NewMembers } from "@/features/community/ui/NewMembers";
import { TrendingTags } from "@/features/community/ui/TrendingTags";
import { failedToLoad } from "@/lib/failed-to-load";

/**
 * The community home. The first screen is the guild's time, standing at what comes next, with the
 * guild's own card showing at its foot; below it, in calm rows, what the last session left behind,
 * what was shared and how the guild is doing. Each part owns its own loading, empty and failed state, so one slow read never blanks the page.
 */
export function CommunityOverview() {
  const { slug = "" } = useParams();
  const query = useCommunity(slug);
  const community = query.data;

  if (failedToLoad(query)) {
    return (
      <LoadFailed message="Could not load this community." query={query} />
    );
  }
  if (community === undefined) {
    return <p className="text-muted-foreground text-base">Loading…</p>;
  }

  return (
    <PageGoesOn
      label={`More about ${community.name}`}
      first={<GuildTime key={slug} community={community} />}
    >
      <div className="mx-auto flex max-w-[75rem] flex-col gap-14">
        <IdentityHero community={community} slug={slug} />
        <ChatChannelWarning slug={slug} />
        <div className="grid grid-cols-1 gap-x-14 gap-y-14 lg:grid-cols-[minmax(0,1.6fr)_minmax(0,1fr)]">
          <div className="flex min-w-0 flex-col gap-14">
            <LastSession slug={slug} />
            <LibraryFeed slug={slug} />
          </div>
          <div className="flex min-w-0 flex-col gap-14">
            <MostLovedFeed slug={slug} />
            <TrendingTags slug={slug} />
            <NewMembers slug={slug} />
          </div>
        </div>
        <CommunityPulse slug={slug} memberCount={community.memberCount} />
      </div>
    </PageGoesOn>
  );
}
