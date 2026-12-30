import { ArrowLeft } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { Link, Outlet, useParams } from "react-router-dom";

import {
  BACK_LABEL,
  useAppReturnPath,
} from "@/components/patterns/settings-return";
import { useEdition } from "@/edition-context";
import { AccountMenu } from "@/features/identity/ui/AccountMenu";

import { DocsMobileNav } from "./DocsMobileNav";
import { DocsNav } from "./DocsNav";
import { OnThisPage } from "./OnThisPage";

/**
 * Docs is a shell-replacing surface, not a page nested inside GlobalShell or
 * CommunityShell: it does not reuse AppShell, which requires a `renderSwitcher` and pulls
 * in the organization and community queries - exactly the coupling that would block the
 * public unauthenticated documentation surface, deferred for now.
 *
 * Owns the open state of the edition's help entry, when it supplies one: the desktop `DocsNav`
 * renders the link at the foot of its page menu via a callback prop, but the dialog itself belongs
 * up here, beside the layout both navs share, not inside a single nav component.
 */
export function DocsShell() {
  const { slug = "" } = useParams();
  const contentRef = useRef<HTMLDivElement>(null);
  const [gettingHelp, setGettingHelp] = useState(false);
  const { HelpEntry } = useEdition();
  const backTo = useAppReturnPath("/");

  // This div is the scroll container now, in place of the host shell's <main> - which
  // reset its own scroll on navigation (see AppShell). An internal scroll container does
  // not do that on its own, so without this a reader landing mid-page on the previous
  // article would stay scrolled to that same offset on the new one.
  const scrollRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (scrollRef.current) scrollRef.current.scrollTop = 0;
  }, [slug]);

  return (
    <div className="flex h-full min-h-0 flex-col">
      <header className="flex shrink-0 items-center justify-between gap-4 px-5 py-3 sm:px-[5vw]">
        <Link
          to={backTo}
          className="text-muted-foreground hover:text-foreground flex min-h-11 items-center gap-2 text-sm font-medium"
        >
          <ArrowLeft size={16} aria-hidden />
          {BACK_LABEL}
        </Link>
        <AccountMenu />
      </header>
      <div
        ref={scrollRef}
        data-testid="docs-scroll"
        // `relative` for the same reason AppShell's <main> carries it: a scroll container
        // that is not a containing block lets absolutely positioned content escape its
        // clip and extend the document's scroll area.
        className="relative min-h-0 flex-1 overflow-y-auto"
      >
        <div className="mx-auto grid w-full max-w-7xl grid-cols-1 gap-0 px-5 sm:px-[5vw] md:grid-cols-[15rem_minmax(0,1fr)] xl:grid-cols-[15rem_minmax(0,1fr)_13rem]">
          <aside className="sticky top-0 hidden max-h-[calc(100dvh_-_5rem)] self-start overflow-y-auto py-6 pr-6 md:block">
            {HelpEntry === null ? (
              <DocsNav />
            ) : (
              <DocsNav onGetHelp={() => setGettingHelp(true)} />
            )}
          </aside>
          {/* min-w-0: without it this grid cell keeps its content's min-width, so a
              wide <pre> code block would stretch the whole page on mobile instead of
              scrolling inside its own box. */}
          <div ref={contentRef} className="min-w-0 py-8 md:px-8">
            <DocsMobileNav />
            <Outlet />
          </div>
          <aside className="sticky top-0 hidden self-start py-10 pl-4 xl:block">
            <OnThisPage containerRef={contentRef} slug={slug} />
          </aside>
        </div>
      </div>
      {HelpEntry !== null && (
        <HelpEntry isOpen={gettingHelp} onOpenChange={setGettingHelp} />
      )}
    </div>
  );
}
