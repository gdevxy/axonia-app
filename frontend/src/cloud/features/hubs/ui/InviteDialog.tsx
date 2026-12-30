import { Share2 } from "lucide-react";

import { Button } from "@/components/ui/Button";
import { CopyButton } from "@/components/ui/CopyButton";
import { Dialog } from "@/components/ui/Dialog";
import type { CommunityDialogProps } from "@/edition";

import { useShareLink } from "../api/use-invites";
import { inviteUrl } from "../domain/invite";

const canShare = (): boolean =>
  typeof navigator !== "undefined" && typeof navigator.share === "function";

function ShareRow({
  code,
  communityName,
}: Readonly<{ code: string; communityName: string }>) {
  const url = inviteUrl(code);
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
  code,
  error,
  communityName,
}: Readonly<{
  code: string | undefined;
  error: string | undefined;
  communityName: string;
}>) {
  if (code !== undefined) {
    return <ShareRow code={code} communityName={communityName} />;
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

/** One shareable link: copy it or hand it to the OS share sheet. Anyone with the link can join. */
export function InviteDialog({
  slug,
  community,
  isOpen,
  onOpenChange,
}: CommunityDialogProps) {
  const { code, error } = useShareLink(slug, isOpen);
  return (
    <Dialog title="Invite people" isOpen={isOpen} onOpenChange={onOpenChange}>
      <div className="flex flex-col gap-4">
        <p className="text-muted-foreground text-sm">
          Anyone with the link can join. Expires in 7 days.
        </p>
        <ShareBody code={code} error={error} communityName={community.name} />
      </div>
    </Dialog>
  );
}
