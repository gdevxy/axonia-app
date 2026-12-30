import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageHeader } from "@/components/patterns/PageHeader";
import { Avatar } from "@/components/ui/Avatar";
import { useMe } from "@/features/identity/api/use-me";
import { failedToLoad } from "@/lib/failed-to-load";
import { userHue } from "@/lib/user-hue";

import { useOwnRing, useWearRing } from "../api/use-ring";
import type { Ring } from "../domain/ring";
import { RingWrap } from "./RingOverlay";
import { RingPicker } from "./RingPicker";

function Preview({ ring }: Readonly<{ ring: Ring | null }>) {
  const me = useMe();
  return (
    <div className="size-22 shrink-0">
      {me.data !== undefined && (
        <RingWrap ring={ring}>
          <Avatar
            name={me.data.displayName}
            hue={userHue(me.data.id)}
            src={me.data.avatarUrl ?? null}
            shape="circle"
            className="size-22 text-3xl"
          />
        </RingWrap>
      )}
    </div>
  );
}

function RingChoice() {
  const own = useOwnRing();
  const wear = useWearRing();

  if (failedToLoad(own)) {
    return <LoadFailed inline message="Could not load the ring." query={own} />;
  }
  if (own.data === undefined) {
    return <p className="text-muted-foreground text-sm">Loading…</p>;
  }
  return (
    <div className="flex flex-col items-center gap-6 sm:flex-row sm:gap-8">
      <Preview ring={own.data} />
      <RingPicker value={own.data} onChoose={(ring) => wear.mutate(ring)} />
    </div>
  );
}

export function RingPage() {
  return (
    <section className="flex flex-col gap-6">
      <PageHeader title="Avatar ring" />
      <RingChoice />
    </section>
  );
}
