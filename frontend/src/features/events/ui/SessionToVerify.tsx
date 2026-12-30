import { useActionItems } from "@/features/events/api/use-action-items";
import type { ActionItem } from "@/features/events/domain/action-item";
import { ActionPointRow } from "@/features/events/ui/ActionPointRow";
import { SessionPart } from "@/features/events/ui/SessionPart";
import { TruncationNotice } from "@/features/events/ui/TruncationNotice";
import { useUsers } from "@/features/identity/api/use-users";

const PAGE_SIZE = 50;

function assigneeIdsOf(items: readonly ActionItem[]): string[] {
  const ids = items
    .map((item) => item.assigneeUserId)
    .filter((id): id is string => id !== null);
  return [...new Set(ids)];
}

interface Props {
  slug: string;
  sessionId: number;
}

const openFirst = (items: readonly ActionItem[]): ActionItem[] =>
  [...items].sort(
    (a, b) => Number(a.outcome !== "OPEN") - Number(b.outcome !== "OPEN"),
  );

/**
 * The checkpoint items this session owes an answer on, and the ones it has already answered.
 *
 * Open items lead; a settled one stays listed, struck through, so the press that settled it has an
 * undo in place rather than requiring the item be hunted down from the session that raised it. Only
 * items genuinely pinned to this session can come back settled: a settled item no longer late-binds
 * to the community's soonest upcoming session (see `checkpointSql`), which is what used to force an
 * `outcome: "OPEN"` filter here.
 */
export function SessionToVerify({ slug, sessionId }: Readonly<Props>) {
  const { data, isPending, isError } = useActionItems(slug, {
    checkpointSessionId: sessionId,
    page: 0,
    size: PAGE_SIZE,
  });
  const items = openFirst(data?.content ?? []);
  const openCount = items.filter((item) => item.outcome === "OPEN").length;
  const users = useUsers(assigneeIdsOf(items)).data ?? {};

  if (isError) {
    return (
      <SessionPart title="To verify">
        <p role="alert" className="text-danger-ink text-sm">
          Could not load what this session owes.
        </p>
      </SessionPart>
    );
  }
  if (isPending || items.length === 0) {
    return null;
  }

  const totalCount = data?.totalElements ?? items.length;

  return (
    <SessionPart title="To verify" count={openCount}>
      <ul className="flex flex-col">
        {items.map((item) => (
          <ActionPointRow
            key={item.id}
            slug={slug}
            item={item}
            users={users}
            hideCheckpoint
          />
        ))}
      </ul>
      <TruncationNotice
        shown={items.length}
        total={totalCount}
        rest="The wrap-up mail lists every one of them."
      />
    </SessionPart>
  );
}
