import { Dialog } from "@/components/ui/Dialog";
import { SeriesForm } from "@/features/events/ui/SeriesForm";

/** Closed state has no date to avoid passing undefined to exactOptionalPropertyTypes props. */
export type ModalState = { open: false } | { open: true; date?: string };

/** Plans a new series, only for whoever may start one. */
export function SeriesDialog({
  slug,
  canStartSeries,
  modal,
  onClose,
}: Readonly<{
  slug: string;
  canStartSeries: boolean;
  modal: ModalState;
  onClose: () => void;
}>) {
  return (
    <Dialog
      isOpen={canStartSeries && modal.open}
      onOpenChange={(open) => {
        if (!open) onClose();
      }}
      title="New series"
      size="2xl"
      pinnedFooter
    >
      {() => (
        <SeriesForm
          slug={slug}
          {...(modal.open && modal.date !== undefined
            ? { defaultStartsOn: modal.date }
            : {})}
          onSaved={onClose}
        />
      )}
    </Dialog>
  );
}
