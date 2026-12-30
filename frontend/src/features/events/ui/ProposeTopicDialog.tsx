import { useState } from "react";

import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { ProposeTopicForm } from "@/features/events/ui/ProposeTopicForm";

export function ProposeTopicDialog({ slug }: Readonly<{ slug: string }>) {
  const [open, setOpen] = useState(false);

  return (
    <>
      <Button variant="outline" size="lg" onPress={() => setOpen(true)}>
        Offer one
      </Button>
      <Dialog isOpen={open} onOpenChange={setOpen} title="Add an idea">
        <ProposeTopicForm
          slug={slug}
          initialKind="OFFER"
          onProposed={() => setOpen(false)}
        />
      </Dialog>
    </>
  );
}
