import { Check } from "lucide-react";
import type { CSSProperties } from "react";
import { Link } from "react-router-dom";

import { Avatar } from "@/components/ui/Avatar";
import { Button } from "@/components/ui/Button";
import { kindHue } from "@/lib/kind-hue";
import { plural } from "@/lib/plural";

import type { PublicHubSummary } from "../domain/hub";

/**
 * One public community in the gallery: identity, reach, one-click join. The name routes by
 * membership: joined, it opens the community (`onOpen`); otherwise it leads to the public preview
 * at /c/<address>, when the hub has one.
 */
export function HubCard({
  hub,
  joined,
  onJoin,
  onOpen,
  isJoining,
}: Readonly<{
  hub: PublicHubSummary;
  joined: boolean;
  onJoin: (id: string) => void;
  onOpen: (id: string) => void;
  isJoining: boolean;
}>) {
  const hue = hub.accentColor ?? kindHue(hub.name);
  return (
    <article
      style={{ "--h": hue } as CSSProperties}
      className="border-border group relative flex items-start gap-4 border-t py-5 before:absolute before:-top-px before:left-0 before:h-0.5 before:w-0 before:rounded-full before:bg-[var(--h)] hover:before:w-full motion-safe:before:transition-[width] motion-safe:before:duration-500"
    >
      <Avatar
        name={hub.name}
        hue={hue}
        src={hub.badgeUrl ?? null}
        className="size-12 text-lg"
      />
      <div className="min-w-0 flex-1">
        <HubName hub={hub} joined={joined} onOpen={onOpen} />
        {hub.tagline !== null && (
          <p className="text-muted-foreground line-clamp-2 text-sm">
            {hub.tagline}
          </p>
        )}
        <p className="text-muted-foreground mt-1 text-xs">
          {plural(hub.memberCount, "member")}
        </p>
      </div>
      {joined ? (
        <span className="text-primary-ink flex min-h-11 shrink-0 items-center gap-1.5 text-sm font-medium">
          <Check size={16} aria-hidden /> Joined
        </span>
      ) : (
        <Button
          variant="outline"
          aria-label={`Join ${hub.name}`}
          onPress={() => onJoin(hub.id)}
          isDisabled={isJoining}
          className="shrink-0"
        >
          Join
        </Button>
      )}
    </article>
  );
}

const NAME =
  "font-display text-foreground focus-visible:ring-focus-ring block max-w-full rounded-sm text-left text-xl leading-tight font-semibold tracking-[-0.02em] break-words outline-none hover:underline hover:underline-offset-4 focus-visible:ring-2";

function HubName({
  hub,
  joined,
  onOpen,
}: Readonly<{
  hub: PublicHubSummary;
  joined: boolean;
  onOpen: (id: string) => void;
}>) {
  if (joined) {
    return (
      <button
        type="button"
        onClick={() => onOpen(hub.id)}
        className={`${NAME} cursor-pointer`}
      >
        {hub.name}
      </button>
    );
  }
  if (hub.address === null) return <span className={NAME}>{hub.name}</span>;
  return (
    <Link to={`/c/${hub.address}`} className={NAME}>
      {hub.name}
    </Link>
  );
}
