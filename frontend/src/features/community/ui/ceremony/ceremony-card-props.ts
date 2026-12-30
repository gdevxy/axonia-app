import type { ReactNode, RefObject } from "react";

import type { StagePlacement } from "@/components/patterns/ceremony/CeremonyStage";
import type { CeremonyClock } from "@/components/patterns/ceremony/clock";
import type { FacepileMember } from "@/components/patterns/MemberFacepile";
import type { Community } from "@/features/community/domain/community";
import type { HeroLayout } from "@/features/community/ui/hero-layout";

export interface CeremonyCardProps {
  community: Community;
  faces: readonly FacepileMember[];
  footer?: ReactNode;
  cornerControl?: ReactNode;
  target: RefObject<HTMLElement | null>;
  settle: "morph" | "fade";
  /** How the card on the page is laid out: the staged one must end as the same shape. */
  layout?: HeroLayout | undefined;
  placement?: StagePlacement;
  onDone: () => void;
  clock?: CeremonyClock;
}
