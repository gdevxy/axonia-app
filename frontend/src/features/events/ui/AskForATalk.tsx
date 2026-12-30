import { type SyntheticEvent, useState } from "react";
import { useSearchParams } from "react-router-dom";

import { FormError } from "@/components/patterns/FormError";
import { Button } from "@/components/ui/Button";
import { useProposeTopic } from "@/features/events/api/use-topics";
import { ProposeTopicDialog } from "@/features/events/ui/ProposeTopicDialog";

/** Asks for a talk in one line; everything else an idea can carry waits behind the second button. */
export function AskForATalk({ slug }: Readonly<{ slug: string }>) {
  const [params] = useSearchParams();
  const [title, setTitle] = useState(params.get("ask") ?? "");
  const [asked, setAsked] = useState<string | null>(null);
  const propose = useProposeTopic(slug);
  const wanted = title.trim();

  function ask(event: SyntheticEvent) {
    event.preventDefault();
    if (wanted === "" || propose.isPending) return;
    propose.mutate(
      { kind: "REQUEST", title: wanted, description: "", tags: [] },
      {
        onSuccess: () => {
          setTitle("");
          setAsked(wanted);
        },
      },
    );
  }

  return (
    <div className="flex flex-col gap-3">
      <form
        onSubmit={ask}
        className="flex max-w-4xl flex-col gap-3 md:flex-row"
      >
        <input
          aria-label="Talk to ask for"
          value={title}
          onChange={(event) => setTitle(event.target.value)}
          placeholder="Which talk is missing?"
          className="border-border-strong bg-surface text-foreground placeholder:text-muted-foreground focus-visible:ring-focus-ring min-h-14 min-w-0 flex-1 rounded-full border px-6 text-lg outline-none focus-visible:ring-2"
        />
        <div className="flex gap-2">
          <Button
            type="submit"
            size="lg"
            isDisabled={wanted === ""}
            isPending={propose.isPending}
            className="flex-1"
          >
            Ask for it
          </Button>
          <ProposeTopicDialog slug={slug} />
        </div>
      </form>
      <p role="status" className="text-muted-foreground text-base empty:hidden">
        {asked !== null && `${asked} is on the list.`}
      </p>
      <FormError error={propose.isError} />
    </div>
  );
}
