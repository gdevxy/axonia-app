import { ExternalLink } from "lucide-react";

import { COFFEE_LABEL, COFFEE_URL } from "../domain/coffee";
import { Mug } from "./Mug";

/** The last thing on a page. Shown to somebody who already belongs to a community. */
export function CoffeeCard({ isMember }: Readonly<{ isMember: boolean }>) {
  if (!isMember) return null;
  return (
    <aside
      aria-labelledby="coffee-title"
      className="border-border has-[a:focus-visible]:ring-focus-ring relative flex flex-col items-center gap-x-8 gap-y-4 border-t py-8 text-center hover:-translate-y-0.5 hover:shadow-md has-[a:focus-visible]:ring-2 motion-safe:transition-[transform,box-shadow] motion-safe:duration-200 sm:flex-row sm:px-8 sm:text-left"
    >
      <Mug className="size-24 shrink-0" />
      <div className="flex min-w-0 flex-1 flex-col items-center gap-x-8 gap-y-5 sm:items-start md:flex-row md:items-center md:justify-between">
        <div className="min-w-0">
          <h2
            id="coffee-title"
            className="font-display text-foreground text-xl font-bold tracking-tight text-balance"
          >
            Free, and made with coffee
          </h2>
          <p className="text-muted-foreground mt-1 text-sm text-balance">
            If axonia made a session better, the next cup can be on you.
          </p>
        </div>
        <a
          href={COFFEE_URL}
          target="_blank"
          rel="noopener noreferrer"
          className="border-border-strong text-foreground inline-flex min-h-11 shrink-0 items-center gap-2 rounded-full border px-6 text-sm font-medium whitespace-nowrap outline-none after:absolute after:inset-0 after:rounded-lg"
        >
          {COFFEE_LABEL}
          <ExternalLink aria-hidden size={14} />
        </a>
      </div>
    </aside>
  );
}
