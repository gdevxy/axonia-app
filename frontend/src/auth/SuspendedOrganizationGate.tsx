import { useQueryClient } from "@tanstack/react-query";
import { type ReactNode, useEffect, useState } from "react";

import {
  clearStoredActiveOrganizationId,
  markAutoEnterAttempted,
} from "@/auth/active-organization";
import { OrganizationOffline } from "@/auth/OrganizationOffline";
import {
  type OrganizationOfflineReason,
  setOrganizationOfflineHandler,
} from "@/auth/token";

/**
 * Swaps the entire authenticated app for one honest screen the moment the backend refuses a
 * request because the Organization is no longer serving, or no longer serves this member.
 *
 * It replaces rather than overlays: every query behind it is going to fail the same way, and a
 * shell that still looks usable while nothing in it works is worse than a screen that says so.
 *
 * Retrying clears the reason and throws away every cached failure with it. Without that the app
 * would come back holding the errors it collapsed on, and a member whose Organization was
 * unsuspended thirty seconds ago would meet the same wall they were just rescued from.
 *
 * An ended membership is forgotten as it is reported, so a reload neither asks for that
 * Organization again nor is sent off into another one.
 */
export function SuspendedOrganizationGate({
  children,
}: Readonly<{ children: ReactNode }>) {
  const [reason, setReason] = useState<OrganizationOfflineReason | undefined>(
    undefined,
  );
  const queryClient = useQueryClient();

  useEffect(() => {
    setOrganizationOfflineHandler((refusal) => {
      if (refusal === "ENDED") {
        clearStoredActiveOrganizationId();
        markAutoEnterAttempted();
      }
      setReason(refusal);
    });
    return () => setOrganizationOfflineHandler(undefined);
  }, []);

  function retry() {
    setReason(undefined);
    void queryClient.resetQueries();
  }

  if (reason !== undefined)
    return <OrganizationOffline reason={reason} onRetry={retry} />;
  return <>{children}</>;
}
