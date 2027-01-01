import { Share2 } from "lucide-react";

import { useReadyInviteLink } from "@/cloud/features/companies/api/use-invite-link";
import { companyErrorMessage } from "@/cloud/features/companies/ui/company-errors";
import { linkTerms } from "@/cloud/features/companies/ui/link-copy";
import { Button } from "@/components/ui/Button";
import { CopyButton } from "@/components/ui/CopyButton";
import { Dialog } from "@/components/ui/Dialog";
import type { CommunityDialogProps } from "@/edition";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { useNow } from "@/lib/use-wake-at";

import { useShareLink } from "../api/use-invites";
import { inviteUrl } from "../domain/invite";

const canShare = (): boolean =>
  typeof navigator !== "undefined" && typeof navigator.share === "function";

function ShareRow({
  url,
  communityName,
}: Readonly<{ url: string; communityName: string }>) {
  const share = () => {
    void navigator
      .share({
        title: communityName,
        text: `Join ${communityName} on Axonia`,
        url,
      })
      .catch(() => undefined);
  };
  return (
    <div className="flex flex-col gap-2">
      <div className="border-border bg-surface-sunken flex items-center gap-2 rounded-md border py-2 pr-2 pl-3">
        <p className="text-foreground flex-1 truncate font-mono text-xs">
          {url}
        </p>
        <CopyButton value={url} label="Copy link" text="Copy link" />
      </div>
      {canShare() && (
        <Button variant="outline" size="sm" onPress={share}>
          <Share2 size={15} aria-hidden />
          Share
        </Button>
      )}
    </div>
  );
}

function ShareBody({
  url,
  error,
  communityName,
}: Readonly<{
  url: string | undefined;
  error: string | undefined;
  communityName: string;
}>) {
  if (url !== undefined) {
    return <ShareRow url={url} communityName={communityName} />;
  }
  if (error !== undefined) {
    return (
      <p role="alert" className="text-danger-ink text-sm">
        {error}
      </p>
    );
  }
  return <p className="text-muted-foreground text-sm">Preparing link…</p>;
}

type Shared = Readonly<{ slug: string; communityName: string }>;

function OwnLink({ slug, communityName }: Shared) {
  const { code, error } = useShareLink(slug, true);
  return (
    <>
      <Terms>Anyone with the link can join. Expires in 7 days.</Terms>
      <ShareBody
        url={code === undefined ? undefined : inviteUrl(code)}
        error={error}
        communityName={communityName}
      />
    </>
  );
}

/** The company's one link, which leads into this community as well. */
function CompanyLink({ slug, communityName }: Shared) {
  const now = useNow();
  const { link, error } = useReadyInviteLink();
  return (
    <>
      <Terms>{linkTerms(link ?? null, now)}</Terms>
      <ShareBody
        url={link === undefined ? undefined : inviteUrl(link.code, slug)}
        error={error === null ? undefined : companyErrorMessage(error)}
        communityName={communityName}
      />
    </>
  );
}

function Terms({ children }: Readonly<{ children: string }>) {
  return <p className="text-muted-foreground text-sm">{children}</p>;
}

/** One shareable link: copy it or hand it to the OS share sheet. Anyone with the link can join. */
export function InviteDialog({
  slug,
  community,
  isOpen,
  onOpenChange,
}: CommunityDialogProps) {
  const { data: organization } = useCurrentOrganization();
  const Link = organization?.kind === "ENTERPRISE" ? CompanyLink : OwnLink;
  return (
    <Dialog title="Invite people" isOpen={isOpen} onOpenChange={onOpenChange}>
      <div className="flex flex-col gap-4">
        <Link slug={slug} communityName={community.name} />
      </div>
    </Dialog>
  );
}
