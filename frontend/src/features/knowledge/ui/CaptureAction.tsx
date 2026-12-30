import { Plus } from "lucide-react";
import { Button as AriaButton } from "react-aria-components";
import { useNavigate } from "react-router-dom";

import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { notify } from "@/components/ui/notice-queue";
import { useManagementAccess } from "@/features/community/api/use-management-access";
import type { Artifact } from "@/features/knowledge/domain/artifact";
import { CaptureArtifactForm } from "@/features/knowledge/ui/CaptureArtifactForm";
import {
  type LightRun,
  useStrandRun,
} from "@/features/strands/api/use-strand-run";

interface Props {
  slug: string;
  /** Told the way to the subject a capture belongs to; a capture without one tells nothing. */
  onAdded: (run: LightRun) => void;
}

function CapturePanel({
  slug,
  onAdded,
  onDone,
}: Readonly<Props & { onDone: () => void }>) {
  const navigate = useNavigate();
  const runTo = useStrandRun(slug);

  function captured(artifact: Artifact) {
    onDone();
    notify(`${artifact.title} is in the library`, {
      label: "Show it",
      onPress: () =>
        void navigate(
          `/communities/${slug}/library?q=${encodeURIComponent(artifact.title)}`,
        ),
    });
    const run = runTo(artifact.tags, artifact.provenance?.sessionId ?? null);
    if (run !== null) onAdded(run);
  }

  return <CaptureArtifactForm slug={slug} onCaptured={captured} />;
}

interface TriggerProps {
  slug: string;
  onPress: () => void;
}

/** In the bar at the top, from the width where it holds every place. Only members may capture. */
export function CaptureButton({ slug, onPress }: Readonly<TriggerProps>) {
  const { member } = useManagementAccess(slug);
  if (!member) return null;
  return (
    <Button onPress={onPress} className="max-lg:hidden">
      Capture
    </Button>
  );
}

/** The same action in the middle of the bar at the foot of a narrow screen. */
export function CaptureTab({ slug, onPress }: Readonly<TriggerProps>) {
  const { member } = useManagementAccess(slug);
  if (!member) return null;
  return (
    <AriaButton
      aria-label="Capture"
      onPress={onPress}
      className="bg-primary text-primary-foreground ring-background focus-visible:outline-focus-ring mx-1 -mt-3 flex size-12 shrink-0 cursor-pointer items-center justify-center rounded-full ring-4 outline-offset-4 transition-transform focus-visible:outline-2 active:scale-95"
    >
      <Plus aria-hidden size={26} />
    </AriaButton>
  );
}

/** Mounted once for both triggers, so turning a phone never closes a half written entry. */
export function CaptureDialog({
  slug,
  isOpen,
  onOpenChange,
  onAdded,
}: Readonly<
  Props & { isOpen: boolean; onOpenChange: (isOpen: boolean) => void }
>) {
  return (
    <Dialog
      isOpen={isOpen}
      onOpenChange={onOpenChange}
      title="Add to the library"
    >
      <CapturePanel
        slug={slug}
        onAdded={onAdded}
        onDone={() => onOpenChange(false)}
      />
    </Dialog>
  );
}
