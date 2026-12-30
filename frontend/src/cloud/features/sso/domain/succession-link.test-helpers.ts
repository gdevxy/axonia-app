import type { SuccessionLink } from "@/cloud/features/sso/domain/connection-succession";
import type { Page } from "@/lib/page";

/**
 * Long and with no space in it, which is what a real corporate address looks like: the row has to
 * be able to break it, and a fourteen-character fixture proves nothing about that.
 */
export const LONG_ADDRESS = "josephine.bloggs-hartley@engineering.old.example";

/** What the gateway asks for, and so what a page of matches holds. */
export const LINK_PAGE_SIZE = 20;

/**
 * One matched member for tests to vary. Shared rather than re-declared per file: the view has both
 * a name and a current address that can each be null, and a per-file copy is a per-file thing to
 * forget.
 */
export function successionLink(
  overrides: Partial<SuccessionLink> = {},
): SuccessionLink {
  return {
    userId: "8f1c2d3e-0000-4000-8000-000000000001",
    displayName: "Jane Okafor",
    matchedAddress: "d.okafor@acme-legacy.com",
    currentAddress: "j.okafor@acme-group.com",
    matchedBy: "REWRITTEN_ADDRESS",
    linkedAt: "2026-10-01T12:00:00Z",
    ...overrides,
  };
}

/** A subject the join does not resolve: the link still lists, naming the one address it holds. */
export const goneLink = successionLink({
  userId: "8f1c2d3e-0000-4000-8000-000000000003",
  displayName: null,
  matchedAddress: LONG_ADDRESS,
  currentAddress: null,
});

export function manyLinks(count: number): SuccessionLink[] {
  return Array.from({ length: count }, (_, index) =>
    successionLink({
      userId: `8f1c2d3e-0000-4000-8000-0000000${String(100 + index)}`,
      displayName: `Member ${String(index)}`,
      matchedAddress: `member${String(index)}@acme-legacy.com`,
      currentAddress: `member${String(index)}@acme-group.com`,
    }),
  );
}

/**
 * `totalElements` is stated separately from the rows given, because the whole point of the paging
 * tests is that the two are not the same number.
 */
export function linkPage(
  content: readonly SuccessionLink[],
  totalElements = content.length,
  number = 0,
): Page<SuccessionLink> {
  return {
    content: [...content],
    totalElements,
    totalPages: Math.max(1, Math.ceil(totalElements / LINK_PAGE_SIZE)),
    number,
    size: LINK_PAGE_SIZE,
  };
}
