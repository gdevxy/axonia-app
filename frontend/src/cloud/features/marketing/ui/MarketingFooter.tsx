import { Wordmark } from "@/cloud/components/ui/Wordmark";

// No link to the imprint: it is withheld until CONTROLLER.address is real.
// The checklist for putting it back is in cloud/features/legal/domain/legal-pages.ts.
const LINKS = [
  { label: "Privacy", href: "/legal/privacy" },
  { label: "Terms", href: "/legal/terms" },
  { label: "Security", href: "/legal/security" },
] as const;

const LINK =
  "text-muted-foreground hover:text-foreground focus-visible:ring-focus-ring inline-flex min-h-11 items-center rounded-sm outline-none focus-visible:ring-2";

export function MarketingFooter() {
  return (
    <footer className="bg-background border-border relative border-t">
      <div className="flex flex-wrap items-center gap-x-7 gap-y-1 px-5 py-8 text-sm sm:px-[5vw]">
        <div className="mr-4 max-sm:w-full max-sm:pb-3">
          <Wordmark size="sm" />
        </div>
        {LINKS.map(({ label, href }) => (
          <a key={label} href={href} className={LINK}>
            {label}
          </a>
        ))}
      </div>
    </footer>
  );
}
