import { MemberAvatar } from "@/components/patterns/MemberAvatar";
import { Button } from "@/components/ui/Button";
import { SearchField } from "@/components/ui/SearchField";
import { SectionTitle } from "@/components/ui/SectionTitle";
import { StatusChip } from "@/components/ui/StatusChip";
import { formatJoinedMonth } from "@/features/community/domain/member-directory";
import { cn } from "@/lib/cn";
import { userHue } from "@/lib/user-hue";

import {
  type Candidate,
  isNew,
  matching,
  type Roster,
} from "../domain/conversion";

const SEARCHED_FROM = 8;

/** Everybody in the community, each to keep or to mark for removal. */
export function WhoComesAlong({
  roster,
  callerId,
  isLocked,
  query,
  onSearch,
  onToggle,
  className,
}: Readonly<{
  roster: Roster;
  callerId: string;
  isLocked: boolean;
  query: string;
  onSearch: (query: string) => void;
  onToggle: (userId: string) => void;
  className?: string;
}>) {
  const shown = matching(roster.members, query);
  return (
    <section className={cn("flex min-w-0 flex-col gap-4", className)}>
      <div className="flex flex-col gap-1">
        <SectionTitle>Who comes along</SectionTitle>
        <p className="text-muted-foreground text-sm">
          Removed people need an Owner to get back in.
        </p>
      </div>
      {roster.members.length >= SEARCHED_FROM && (
        <SearchField
          label="Search people"
          placeholder="Search people"
          value={query}
          onChange={onSearch}
        />
      )}
      {shown.length === 0 ? (
        <p className="text-muted-foreground py-4">
          Nobody matches “{query.trim()}”.
        </p>
      ) : (
        <ul className="flex flex-col">
          {shown.map((member) => (
            <Row
              key={member.userId}
              member={member}
              isCaller={member.userId === callerId}
              isMarked={roster.marked.has(member.userId)}
              isNew={isNew(roster, member.userId)}
              isLocked={isLocked}
              onToggle={onToggle}
            />
          ))}
        </ul>
      )}
    </section>
  );
}

function standingOf(member: Candidate, isCaller: boolean): string {
  const joined = formatJoinedMonth(member.joinedAt);
  return [
    isCaller ? "Me" : "",
    member.owner ? "Owner" : "",
    joined === "" ? "" : `Joined ${joined}`,
  ]
    .filter((part) => part !== "")
    .join(" · ");
}

function Row({
  member,
  isCaller,
  isMarked,
  isNew: isNewcomer,
  isLocked,
  onToggle,
}: Readonly<{
  member: Candidate;
  isCaller: boolean;
  isMarked: boolean;
  isNew: boolean;
  isLocked: boolean;
  onToggle: (userId: string) => void;
}>) {
  const { userId, displayName } = member;
  const act = isMarked ? "Keep" : "Remove";
  return (
    <li className="border-border flex min-h-18 items-center gap-3 border-t py-3">
      <MemberAvatar
        name={displayName}
        hue={userHue(userId)}
        subject={userId}
        src={member.avatarUrl}
        className={cn("size-10", isMarked && "opacity-50 grayscale")}
      />
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
          <span
            className={cn(
              "min-w-0 font-semibold wrap-anywhere",
              isMarked && "text-muted-foreground line-through",
            )}
          >
            {displayName}
          </span>
          {isNewcomer && <StatusChip tone="primary" label="New" />}
        </div>
        <span className="text-muted-foreground text-sm">
          {standingOf(member, isCaller)}
        </span>
      </div>
      {!isCaller && (
        <Button
          variant={isMarked ? "outline" : "danger-outline"}
          aria-label={`${act} ${displayName}`}
          isDisabled={isLocked}
          onPress={() => onToggle(userId)}
          className="min-w-26 shrink-0 max-lg:scroll-mb-48"
        >
          {act}
        </Button>
      )}
    </li>
  );
}
