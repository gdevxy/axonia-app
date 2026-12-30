import { Link } from "react-router-dom";

import { NerveVeil } from "@/components/nerve/NerveVeil";
import { buttonClass } from "@/components/ui/Button";
import { CREATE_HERO } from "@/features/community/ui/lobby/lobby-copy";

/** An organization with no community yet invites founding the first one, or, for a person who
 *  cannot found one, simply says so. */
export function LobbyCreateHero({
  canCreate,
}: Readonly<{ canCreate: boolean }>) {
  const title = canCreate ? CREATE_HERO.title : CREATE_HERO.absent;
  return (
    <section
      aria-label={title}
      className="undrawn:max-md:justify-start undrawn:max-md:pt-10 flex min-h-[calc(100dvh-14rem)] flex-col items-start justify-end pb-6 md:justify-center md:pb-0"
    >
      <NerveVeil side="beside" />
      <h1 className="font-display text-foreground max-w-[12ch] text-[2.5rem] leading-[1.02] font-semibold tracking-[-0.04em] text-balance md:text-[4rem]">
        {title}
      </h1>
      <p className="text-muted-foreground mt-5 max-w-[34ch] text-lg">
        {CREATE_HERO.body}
      </p>
      {canCreate && (
        <Link
          to="/communities/new"
          className={buttonClass("primary", "md", "mt-8")}
        >
          {CREATE_HERO.action}
        </Link>
      )}
    </section>
  );
}
