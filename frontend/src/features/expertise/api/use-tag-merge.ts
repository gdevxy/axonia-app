import { useMutation, useQueryClient } from "@tanstack/react-query";

import { notify, notifyError } from "@/components/ui/notice-queue";
import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { expertiseKeys } from "@/features/expertise/api/query-keys";
import { useInvalidateCommunityAndSelf } from "@/features/expertise/api/use-curation";
import type { NamedArea } from "@/features/expertise/domain/named-area";

const gateway = httpExpertiseGateway;

function mergedMessage(variants: string[], canonical: string): string {
  return `Merged ${variants.join(", ")} → ${canonical}`;
}

interface Merged {
  readonly variants: readonly string[];
  readonly canonical: string;
  /** The subject each of the tags stood in; null for one in none. */
  readonly stood: ReadonlyMap<string, number | null>;
}

/** A merge leaves one placement of them all, so each tag goes back to where it stood once it is on its own again. */
async function takeApart(slug: string, { variants, canonical, stood }: Merged) {
  await Promise.all(variants.map((variant) => gateway.split(slug, variant)));
  const wasPlaced = variants.some((variant) => stood.get(variant) !== null);
  if (wasPlaced && stood.get(canonical) === null)
    await gateway.removeFromNamedArea(slug, canonical);
  for (const variant of variants) {
    const subject = stood.get(variant) ?? null;
    if (subject !== null)
      await gateway.placeInNamedArea(slug, subject, variant);
  }
}

export function useTagMerge(slug: string) {
  const queryClient = useQueryClient();
  const invalidate = useInvalidateCommunityAndSelf(slug);

  const undo = useMutation({
    mutationFn: (merged: Merged) => takeApart(slug, merged),
    onSettled: invalidate,
    onError: () => notifyError("Couldn't undo all of that merge."),
  });

  const whereTheyStand = (tags: readonly string[]) => {
    const areas =
      queryClient.getQueryData<NamedArea[]>(expertiseKeys.namedAreas(slug)) ??
      [];
    return new Map(
      tags.map((tag) => [
        tag,
        areas.find((area) => area.tags.includes(tag))?.id ?? null,
      ]),
    );
  };

  const merge = useMutation({
    onMutate: ({ variants, canonical }) =>
      whereTheyStand([...variants, canonical]),
    mutationFn: ({
      variants,
      canonical,
    }: {
      variants: string[];
      canonical: string;
    }) => gateway.mergeBatch(slug, variants, canonical),
    onSuccess: (_data, { variants, canonical }, stood) => {
      void invalidate();
      notify(mergedMessage(variants, canonical), {
        label: variants.length > 1 ? "Undo all" : "Undo",
        onPress: () => undo.mutate({ variants, canonical, stood }),
      });
    },
    onError: () => notifyError("Couldn't merge those tags."),
  });

  // Undoing a split re-merges the variant back into the canonical it left.
  const undoSplit = useMutation({
    mutationFn: ({
      variant,
      canonical,
    }: {
      variant: string;
      canonical: string;
    }) => gateway.mergeBatch(slug, [variant], canonical),
    onSuccess: invalidate,
  });

  const split = useMutation({
    mutationFn: ({ variant }: { variant: string; canonical: string }) =>
      gateway.split(slug, variant),
    onSuccess: (_data, { variant, canonical }) => {
      void invalidate();
      notify(`Split ${variant} out of ${canonical}`, {
        label: "Undo",
        onPress: () => undoSplit.mutate({ variant, canonical }),
      });
    },
    onError: () => notifyError("Couldn't split that tag."),
  });

  return {
    mergeInto: (variants: string[], canonical: string) =>
      merge.mutate({ variants, canonical }),
    splitOff: (variant: string, canonical: string) =>
      split.mutate({ variant, canonical }),
  };
}
