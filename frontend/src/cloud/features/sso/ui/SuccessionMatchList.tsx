import { useState } from "react";

import {
  useSuccessionLinks,
  useUndoSuccessionLink,
} from "@/cloud/features/sso/api/use-succession";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import type { SuccessionLink } from "@/cloud/features/sso/domain/connection-succession";
import { formatStamp } from "@/cloud/features/sso/ui/steps/StepVerdict";
import { ConfirmActionDialog } from "@/components/patterns/ConfirmActionDialog";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Pagination } from "@/components/patterns/Pagination";
import { Button } from "@/components/ui/Button";
import { SearchField } from "@/components/ui/SearchField";
import { failedToLoad, type RetryableRead } from "@/lib/failed-to-load";
import { type Page, pageAfterRemoval } from "@/lib/page";

const SEARCH_LABEL = "Search matches";

const SEARCH_PLACEHOLDER = "Search by name or address…";

const NOTHING_MATCHED = "No member has been matched.";

const NOTHING_FOUND = "No member matches that search.";

/** The retention period is a server-side property; a number written here would drift from it. */
const MATCHES_PURGED = "The list of matches is no longer kept.";

/**
 * `SuccessionLinks.undo` clears only this connection's link, and that link was what
 * `alreadyLinkedHere` read: while the window is open the next sign-in matches again.
 */
const UNDO_CONSEQUENCE =
  "The arrival is taken off the account it was joined to. Anything already done under that account stays. While the window is open the address can match again on the next sign-in, so close the succession first.";

const MATCHED_BY_LABEL: Record<SuccessionLink["matchedBy"], string> = {
  EXACT_ADDRESS: "Address already held",
  REWRITTEN_ADDRESS: "Address rewritten",
};

/**
 * The address the rule matched, and where it leads now, or null when there is nothing left to add.
 *
 * The null case reads off what the row's first line drew rather than off what an unresolved subject
 * nulls: `MatchRow` heads a nameless row with `matchedAddress`, so a second line repeating it would
 * draw an arrow pointing at itself.
 */
function addressLine(link: SuccessionLink): string | null {
  const headlineIsTheMatchedAddress = link.displayName === null;
  if (
    link.currentAddress !== null &&
    link.currentAddress !== link.matchedAddress
  ) {
    return `${link.matchedAddress} → ${link.currentAddress}`;
  }
  return headlineIsTheMatchedAddress ? null : link.matchedAddress;
}

/** Undeclared while a page is in flight: a count is worse wrong than absent. */
function headingTotal(
  page: Page<SuccessionLink> | undefined,
  q: string,
  matchedCount: number,
): number | undefined {
  if (q !== "") {
    return page?.totalElements;
  }
  return page?.totalElements ?? matchedCount;
}

function MatchesHeading({ total }: Readonly<{ total: number | undefined }>) {
  return (
    <h3 className="text-foreground text-sm font-semibold">
      {total === undefined
        ? "Matched members"
        : `Matched members (${String(total)})`}
    </h3>
  );
}

interface MatchesStatusProps {
  isPending: boolean;
  failure: RetryableRead | undefined;
  isEmpty: boolean;
  isSearching: boolean;
}

function MatchesStatus({
  isPending,
  failure,
  isEmpty,
  isSearching,
}: Readonly<MatchesStatusProps>) {
  if (failure !== undefined) {
    return (
      <LoadFailed
        inline
        message="Could not load the matched members."
        query={failure}
      />
    );
  }
  if (isPending) {
    return <p className="text-muted-foreground text-sm">Loading…</p>;
  }
  if (isEmpty) {
    return (
      <p className="text-muted-foreground text-sm">
        {isSearching ? NOTHING_FOUND : NOTHING_MATCHED}
      </p>
    );
  }
  return null;
}

interface MatchRowProps {
  link: SuccessionLink;
  canWrite: boolean;
  onUndo: (link: SuccessionLink) => void;
}

function MatchRow({ link, canWrite, onUndo }: Readonly<MatchRowProps>) {
  const addresses = addressLine(link);
  return (
    <li className="border-border flex flex-wrap items-center justify-between gap-3 border-t py-4">
      <div className="flex min-w-0 flex-col gap-0.5">
        {/* `break-words`: a flex column floors at its longest unbreakable run, and a corporate
            address has no space in it, so without this the phone layout overflows. */}
        <span className="text-foreground text-sm font-medium break-words">
          {link.displayName ?? link.matchedAddress}
        </span>
        {addresses !== null && (
          <span className="text-muted-foreground text-xs break-words">
            {addresses}
          </span>
        )}
        <span className="text-muted-foreground text-xs">
          {MATCHED_BY_LABEL[link.matchedBy]}, matched{" "}
          {formatStamp(link.linkedAt)}
        </span>
      </div>
      {canWrite && (
        <Button
          variant="ghost"
          size="sm"
          // The address rather than the name: two members can share a display name.
          aria-label={`Undo ${link.matchedAddress}`}
          onPress={() => onUndo(link)}
        >
          Undo
        </Button>
      )}
    </li>
  );
}

interface SearchableMatchesProps {
  connectionId: number;
  canWrite: boolean;
  matchedCount: number;
}

function SearchableMatches({
  connectionId,
  canWrite,
  matchedCount,
}: Readonly<SearchableMatchesProps>) {
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const links = useSuccessionLinks(connectionId, { q, page });
  const { data, isPending } = links;
  const undo = useUndoSuccessionLink();
  const [undoing, setUndoing] = useState<SuccessionLink | null>(null);
  const [error, setError] = useState<string | null>(null);
  const rows = data?.content ?? [];

  // Narrowing the search re-pages from the start: page 3 of everyone is almost never a page of
  // Okafor, and an out-of-range page answers empty, which reads as "nobody matched".
  function search(value: string) {
    setQ(value);
    setPage(0);
  }

  function confirm(link: SuccessionLink) {
    setError(null);
    undo.mutate(
      { connectionId, userId: link.userId },
      {
        onSuccess: () => {
          setUndoing(null);
          setPage(pageAfterRemoval(page, rows.length - 1));
        },
        onError: (e) =>
          setError(messageOf(e, "The match could not be undone.")),
      },
    );
  }

  return (
    <div className="flex flex-col gap-3">
      <MatchesHeading total={headingTotal(data, q, matchedCount)} />
      {matchedCount > 0 && (
        <SearchField
          label={SEARCH_LABEL}
          value={q}
          onChange={search}
          placeholder={SEARCH_PLACEHOLDER}
          className="max-w-sm"
        />
      )}
      <MatchesStatus
        isPending={isPending}
        failure={failedToLoad(links) ? links : undefined}
        isEmpty={rows.length === 0}
        isSearching={q !== ""}
      />
      {rows.length > 0 && (
        <ul className="flex flex-col gap-2">
          {rows.map((link) => (
            <MatchRow
              key={link.userId}
              link={link}
              canWrite={canWrite}
              onUndo={setUndoing}
            />
          ))}
        </ul>
      )}
      {data !== undefined && data.totalPages > 1 && (
        <Pagination
          page={data.number}
          totalPages={data.totalPages}
          onPageChange={setPage}
        />
      )}
      <ConfirmActionDialog
        isOpen={undoing !== null}
        title="Undo this match?"
        body={UNDO_CONSEQUENCE}
        error={error}
        confirmLabel="Undo"
        isPending={undo.isPending}
        onCancel={() => {
          setError(null);
          setUndoing(null);
        }}
        onConfirm={() => {
          if (undoing !== null) {
            confirm(undoing);
          }
        }}
      />
    </div>
  );
}

interface SuccessionMatchListProps {
  connectionId: number;
  canWrite: boolean;
  matchesPurged: boolean;
  matchedCount: number;
}

/**
 * Outlives the window: closing ends the matching, not the record of what it decided.
 *
 * Retention eventually deletes the rows and keeps only their count, so past the sweep the headline
 * is read off the connection. Read off an emptied page it would fall to zero and say that nobody
 * had ever matched.
 *
 * A purged succession that matched nobody says so rather than announcing a deleted list: both are
 * true of it, and "no member has been matched" is the one an administrator came to find out.
 */
export function SuccessionMatchList({
  connectionId,
  canWrite,
  matchesPurged,
  matchedCount,
}: Readonly<SuccessionMatchListProps>) {
  if (matchesPurged) {
    return (
      <div className="flex flex-col gap-3">
        <MatchesHeading total={matchedCount} />
        <p className="text-muted-foreground text-sm">
          {matchedCount === 0 ? NOTHING_MATCHED : MATCHES_PURGED}
        </p>
      </div>
    );
  }
  return (
    <SearchableMatches
      connectionId={connectionId}
      canWrite={canWrite}
      matchedCount={matchedCount}
    />
  );
}
