import { ConfirmActionDialog } from "@/components/patterns/ConfirmActionDialog";
import type { useNamedAreaActions } from "@/features/expertise/api/use-named-areas";
import type { useTagLifecycle } from "@/features/expertise/api/use-tag-lifecycle";
import type { NamedArea } from "@/features/expertise/domain/named-area";
import { DeleteTagDialog } from "@/features/expertise/ui/DeleteTagDialog";
import { NamedAreaNameDialog } from "@/features/expertise/ui/NamedAreaNameDialog";
import { RenameTagDialog } from "@/features/expertise/ui/RenameTagDialog";

/** The one question on screen. */
export type CurationQuestion =
  | { readonly ask: "new subject"; readonly tags: string[] }
  | { readonly ask: "rename subject"; readonly area: NamedArea }
  | { readonly ask: "delete subject"; readonly area: NamedArea }
  | { readonly ask: "rename tag"; readonly tag: string }
  | { readonly ask: "delete tag"; readonly tag: string };

function nameDraft(question: CurationQuestion | null) {
  if (question?.ask === "new subject")
    return {
      title: "New subject",
      confirmLabel: "Create",
      name: "",
      tags: question.tags,
    };
  if (question?.ask === "rename subject")
    return {
      title: `Rename ${question.area.name}`,
      confirmLabel: "Rename",
      name: question.area.name,
      tags: [],
    };
  return null;
}

export function CurationDialogs({
  slug,
  question,
  existingTags,
  subjectActions,
  tagActions,
  onDone,
  onCancel,
}: Readonly<{
  slug: string;
  question: CurationQuestion | null;
  existingTags: string[];
  subjectActions: ReturnType<typeof useNamedAreaActions>;
  tagActions: Pick<
    ReturnType<typeof useTagLifecycle>,
    "renameTag" | "deleteTag"
  >;
  /** Answered, so whatever was picked for it is dealt with. */
  onDone: () => void;
  onCancel: () => void;
}>) {
  const renamed = question?.ask === "rename tag" ? question.tag : null;
  const deleted = question?.ask === "delete tag" ? question.tag : null;
  const doomed = question?.ask === "delete subject" ? question.area : null;

  function name(value: string) {
    if (question?.ask === "rename subject")
      subjectActions.renameNamedArea(question.area.id, value);
    if (question?.ask === "new subject")
      subjectActions.createNamedArea(value, question.tags);
    onDone();
  }

  return (
    <>
      <NamedAreaNameDialog
        draft={nameDraft(question)}
        onCancel={onCancel}
        onConfirm={name}
      />
      <ConfirmActionDialog
        isOpen={doomed !== null}
        title={`Delete ${doomed?.name ?? ""}?`}
        body="Its tags stay, in no subject."
        error={null}
        confirmLabel="Delete"
        isPending={false}
        onCancel={onCancel}
        onConfirm={() => {
          if (doomed !== null) subjectActions.deleteNamedArea(doomed);
          onDone();
        }}
      />
      <RenameTagDialog
        tag={renamed}
        existingTags={existingTags}
        onCancel={onCancel}
        onConfirm={(to) => {
          if (renamed !== null) tagActions.renameTag(renamed, to);
          onDone();
        }}
      />
      <DeleteTagDialog
        slug={slug}
        tag={deleted}
        onCancel={onCancel}
        onConfirm={() => {
          if (deleted !== null) tagActions.deleteTag(deleted);
          onDone();
        }}
      />
    </>
  );
}
