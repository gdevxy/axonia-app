import { Logo } from "@/components/ui/Logo";
import { cn } from "@/lib/cn";

type WordmarkSize = "sm" | "md";

const MARK_SIZE: Record<WordmarkSize, number> = { sm: 28, md: 30 };
const LABEL_CLASS: Record<WordmarkSize, string> = {
  sm: "text-base",
  md: "text-lg",
};

/**
 * The brand chip and the name beside it: how axonia signs a page. One component so the
 * surfaces that sign it - the marketing header, the marketing footer, and the legal
 * documents that render outside the app shell - cannot drift apart.
 *
 * The signature is the way home, which is what a reader tries first on any page that is not
 * the landing page. It is the component's own job rather than each caller's: only the legal
 * documents ever wrapped it in a link, so another page shipped a wordmark that looked
 * clickable and did nothing.
 *
 * A plain anchor rather than a router Link: every surface that renders this is prerendered
 * and served as its own HTML file, so it must work before any JavaScript runs.
 */
export function Wordmark({ size = "md" }: Readonly<{ size?: WordmarkSize }>) {
  return (
    <a
      href="/"
      aria-label="axonia home"
      className="focus-visible:ring-focus-ring flex items-center gap-2 rounded-md outline-none focus-visible:ring-2"
    >
      <Logo size={MARK_SIZE[size]} />
      <span className={cn("font-display font-bold", LABEL_CLASS[size])}>
        axonia
      </span>
    </a>
  );
}
