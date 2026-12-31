import { Link } from "react-router-dom";

import { MemberAvatar } from "@/components/patterns/MemberAvatar";
import { useLearners } from "@/features/learning/api/use-learning";
import type { Learner } from "@/features/learning/domain/learning";
import { declaredOn } from "@/lib/declared-on";
import { userHue } from "@/lib/user-hue";

interface Props {
  slug: string;
  tag: string;
}

function People({ learners }: Readonly<{ learners: Learner[] }>) {
  if (learners.length === 0) {
    return (
      <p className="text-muted-foreground text-sm">
        Nobody wants to learn this area.
      </p>
    );
  }
  return (
    <ul className="grid grid-cols-1 gap-3 @md:grid-cols-2">
      {learners.map((learner) => (
        <li key={learner.userId} className="flex min-w-0 items-center gap-3">
          <MemberAvatar
            name={learner.displayName}
            hue={userHue(learner.userId)}
            subject={learner.userId}
            src={learner.avatarUrl}
            className="size-8 text-xs"
          />
          <div className="min-w-0">
            <p className="text-foreground truncate text-sm font-medium">
              {learner.displayName}
            </p>
            <p className="text-muted-foreground text-xs">
              Since {declaredOn(learner.declaredAt)}
            </p>
          </div>
        </li>
      ))}
    </ul>
  );
}

export function LearnersList({ slug, tag }: Readonly<Props>) {
  const learners = useLearners(slug, tag);

  return (
    <section className="border-border @container mt-3 flex flex-col gap-4 border-t pt-4 pb-1">
      <h3 className="sr-only">Want to learn {tag}</h3>
      {learners.isLoading && (
        <p className="text-muted-foreground text-sm">Loading…</p>
      )}
      {learners.isError && (
        <p role="alert" className="text-danger-ink text-sm">
          Could not load the learners.
        </p>
      )}
      {learners.data !== undefined && <People learners={learners.data} />}
      <Link
        to={`/communities/${slug}/expertise?term=${encodeURIComponent(tag)}`}
        className="text-primary-ink w-fit max-w-full text-sm font-medium wrap-anywhere underline underline-offset-4"
      >
        See who knows {tag}
      </Link>
    </section>
  );
}
