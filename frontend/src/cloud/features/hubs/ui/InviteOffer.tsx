import type { PropsWithChildren } from "react";

import { useMayInvite } from "../api/use-may-invite";

/** Shows what it wraps to whoever may invite people into the community. */
export function InviteOffer({
  slug,
  children,
}: Readonly<PropsWithChildren<{ slug: string }>>) {
  return useMayInvite(slug) ? <>{children}</> : null;
}
