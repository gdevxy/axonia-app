import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";

import { FOLLOWS_COMMUNITY_UPDATES } from "@/features/community/api/query-keys";

import { httpHubsGateway } from "../adapters/http-hubs-gateway";
import type { CreateInviteInput, InviteAddress } from "../domain/invite";
import { hubKeys } from "./query-keys";

const gateway = httpHubsGateway;

/** The active links the caller may see: an organizer sees all, a member their own. */
export function useInvites(slug: string, enabled: boolean) {
  return useQuery({
    queryKey: hubKeys.invites(slug),
    queryFn: () => gateway.listInvites(slug),
    meta: FOLLOWS_COMMUNITY_UPDATES,
    enabled,
  });
}

export function useCreateInvite(slug: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateInviteInput) => gateway.createInvite(slug, input),
    onSuccess: () =>
      queryClient.invalidateQueries({ queryKey: hubKeys.invites(slug) }),
  });
}

/** Anonymous: renders the invite landing for logged-out visitors too. */
export function useInvitePreview(address: InviteAddress) {
  return useQuery({
    queryKey: hubKeys.invitePreview(address),
    queryFn: () => gateway.invitePreview(address),
    meta: FOLLOWS_COMMUNITY_UPDATES,
  });
}

export function useAcceptInvite() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (address: InviteAddress) => gateway.acceptInvite(address),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: hubKeys.all }),
  });
}

const INVITE_EXPIRY_DAYS = 7;

/**
 * The single link the share surface hands out: reuse the newest active unlimited link, or mint a
 * fresh 7-day one. Creation fires at most once per open (guarded so re-renders never double-mint).
 */
export function useShareLink(slug: string, enabled: boolean) {
  const { data: invites } = useInvites(slug, enabled);
  const { mutate: create } = useCreateInvite(slug);
  const [code, setCode] = useState<string | undefined>(undefined);
  const [error, setError] = useState<string | undefined>(undefined);
  const requested = useRef(false);

  const reusable =
    enabled && invites !== undefined
      ? invites.find((entry) => entry.maxUses === null)
      : undefined;

  // Reusing an existing link is a pure derivation from `invites` (already available at
  // render time), not a side effect: adjust state during render (React docs: "You Might
  // Not Need an Effect"). Guarded by `code === undefined` so it fires once and never
  // loops; refs can't be read during render, so the double-mint guard stays in the effect.
  if (reusable !== undefined && code === undefined) {
    setCode(reusable.code);
  }

  useEffect(() => {
    if (
      !enabled ||
      invites === undefined ||
      code !== undefined ||
      requested.current ||
      reusable !== undefined
    ) {
      return;
    }
    requested.current = true;
    setError(undefined);
    create(
      { expiresInDays: INVITE_EXPIRY_DAYS, maxUses: null },
      {
        onSuccess: (invite) => setCode(invite.code),
        onError: (cause) => {
          requested.current = false;
          setError(cause.message);
        },
      },
    );
  }, [enabled, invites, code, create, reusable]);

  return { code, error };
}
