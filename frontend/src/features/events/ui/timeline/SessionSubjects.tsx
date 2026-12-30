import { useParams } from "react-router-dom";

import { strandColor } from "@/components/nerve/spectrum";
import { useStrands } from "@/features/strands/api/use-strands";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

/** The subjects a session took up, each in the colour of its strand. */
export function SessionSubjects({
  sessionId,
}: Readonly<{ sessionId: number | null }>) {
  const { slug = "" } = useParams();
  const dark = useIsDarkTheme();
  const guild = useStrands(slug).data;
  const session = guild?.sessions.find(({ id }) => id === sessionId);
  if (guild === undefined || session === undefined) return null;
  if (session.talks.length === 0) return null;
  return (
    <span className="text-muted-foreground mt-1.5 flex flex-wrap gap-x-4 gap-y-1 text-sm">
      {session.talks.map(({ strand }) => (
        <span key={strand} className="inline-flex items-center gap-2">
          <span
            aria-hidden
            className="h-1 w-4 rounded-full"
            style={{
              backgroundColor: strandColor(strand, guild.strands.length, dark),
            }}
          />
          {guild.strands[strand]?.name}
        </span>
      ))}
    </span>
  );
}
