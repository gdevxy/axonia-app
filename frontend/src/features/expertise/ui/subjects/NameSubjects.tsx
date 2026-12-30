import { Link } from "react-router-dom";

import { buttonClass } from "@/components/ui/Button";
import { useManagementAccess } from "@/features/community/api/use-management-access";

/** Offers whoever curates the tags to name the subjects that were only guessed from them. */
export function NameSubjects({ slug }: Readonly<{ slug: string }>) {
  const { curation } = useManagementAccess(slug);
  if (!curation) return null;
  return (
    <section className="border-border flex flex-col items-start gap-4 border-t py-8 sm:flex-row sm:items-center sm:justify-between">
      <div>
        <h2 className="font-display text-2xl font-semibold tracking-[-0.025em]">
          These subjects are guessed from tags
        </h2>
        <p className="text-muted-foreground mt-1 max-w-[56ch] text-base">
          A few named areas group the tags and give every strand a clear name.
        </p>
      </div>
      <Link
        to={`/communities/${slug}/expertise/curation`}
        className={buttonClass("outline")}
      >
        Name the subjects
      </Link>
    </section>
  );
}
