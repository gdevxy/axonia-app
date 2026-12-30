import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef } from "react";

import { notify, notifyError } from "@/components/ui/notice-queue";
import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { expertiseKeys } from "@/features/expertise/api/query-keys";
import { namedAreaErrorMessage } from "@/features/expertise/curation-errors";
import type { NamedArea } from "@/features/expertise/domain/named-area";
import { strandsKeys } from "@/features/strands/api/query-keys";

const gateway = httpExpertiseGateway;

/** The stored list, including tags the map cannot draw. */
export function useNamedAreas(slug: string) {
  return useQuery({
    queryKey: expertiseKeys.namedAreas(slug),
    queryFn: () => gateway.namedAreas(slug),
  });
}

function failed(fallback: string) {
  return (error: unknown) =>
    notifyError(namedAreaErrorMessage(error, fallback));
}

async function createHolding(slug: string, name: string, tags: string[]) {
  const created = await gateway.createNamedArea(slug, name);
  const placements = await Promise.allSettled(
    tags.map((tag) => gateway.placeInNamedArea(slug, created.id, tag)),
  );
  const allPlaced = placements.every((p) => p.status === "fulfilled");
  return { created, allPlaced };
}

function reportCreated({
  created,
  allPlaced,
}: {
  created: NamedArea;
  allPlaced: boolean;
}) {
  if (allPlaced) notify(`Created ${created.name}`);
  else notifyError(`Created ${created.name}, but some tags were not placed.`);
}

/** A tag sits in one named area at most, so the one that takes it is the only one that keeps it. */
function moved(areas: NamedArea[], tag: string, into: number | null) {
  return areas.map((area) => {
    const others = area.tags.filter((held) => held !== tag);
    return { ...area, tags: area.id === into ? [...others, tag] : others };
  });
}

/** Exact on the map: its contributions sit under the same prefix, and a named area moves none of them. */
export function useNamedAreaActions(slug: string) {
  const queryClient = useQueryClient();
  const invalidate = () =>
    Promise.all([
      queryClient.invalidateQueries({
        queryKey: expertiseKeys.map(slug),
        exact: true,
      }),
      queryClient.invalidateQueries({
        queryKey: expertiseKeys.namedAreas(slug),
      }),
      queryClient.invalidateQueries({ queryKey: strandsKeys.community(slug) }),
    ]);

  const onTheWay = useRef(0);

  /** Shown where it was let go at once; what the server says replaces it. */
  async function showMoved(tag: string, into: number | null) {
    onTheWay.current += 1;
    const queryKey = expertiseKeys.namedAreas(slug);
    await queryClient.cancelQueries({ queryKey });
    queryClient.setQueryData<NamedArea[]>(
      queryKey,
      (areas) => areas && moved(areas, tag, into),
    );
  }

  /** Of several tags on the way, the last to arrive reads the list again, or the earlier ones would jump back. */
  const settleMoves = () => {
    onTheWay.current -= 1;
    return onTheWay.current === 0 ? invalidate() : undefined;
  };

  const create = useMutation({
    mutationFn: ({ name, tags }: { name: string; tags: string[] }) =>
      createHolding(slug, name, tags),
    onSuccess: reportCreated,
    onSettled: invalidate,
    onError: failed("Couldn’t create that subject."),
  });

  const rename = useMutation({
    mutationFn: ({ id, name }: { id: number; name: string }) =>
      gateway.renameNamedArea(slug, id, name),
    onSuccess: (_data, { name }) => notify(`Renamed to ${name}`),
    onSettled: invalidate,
    onError: failed("Couldn’t rename that subject."),
  });

  const remove = useMutation({
    mutationFn: (namedArea: NamedArea) =>
      gateway.deleteNamedArea(slug, namedArea.id),
    onSuccess: (_data, namedArea) => notify(`Deleted ${namedArea.name}`),
    onSettled: invalidate,
    onError: failed("Couldn’t delete that subject."),
  });

  const place = useMutation({
    onMutate: ({ id, tag }) => showMoved(tag, id),
    mutationFn: ({ id, tag }: { id: number; tag: string }) =>
      gateway.placeInNamedArea(slug, id, tag),
    onSettled: settleMoves,
    onError: failed("Couldn’t place that tag."),
  });

  const takeOut = useMutation({
    onMutate: (tag) => showMoved(tag, null),
    mutationFn: (tag: string) => gateway.removeFromNamedArea(slug, tag),
    onSettled: settleMoves,
    onError: failed("Couldn’t take that tag out."),
  });

  return {
    createNamedArea: (name: string, tags: string[] = []) =>
      create.mutate({ name, tags }),
    renameNamedArea: (id: number, name: string) => rename.mutate({ id, name }),
    deleteNamedArea: (namedArea: NamedArea) => remove.mutate(namedArea),
    placeInNamedArea: (id: number, tag: string) => place.mutate({ id, tag }),
    removeFromNamedArea: (tag: string) => takeOut.mutate(tag),
  };
}
