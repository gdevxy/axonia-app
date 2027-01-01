import type { ReactNode, RefObject } from "react";

import { CeremonyStage } from "@/components/patterns/ceremony/CeremonyStage";
import { applyCues } from "@/components/patterns/ceremony/cues";

import {
  COMPANY_LENGTH,
  companyCues,
  companyPainter,
} from "./company-choreography";

export interface CompanyStageProps {
  target: RefObject<HTMLElement | null>;
  onDone: () => void;
  children: ReactNode;
}

const CUES = companyCues();
const onFrame = (card: HTMLElement, t: number) => applyCues(card, CUES, t);

/** The public communities drift away, walls draw themselves, and the company's name goes up. */
export function CompanyStage({
  target,
  onDone,
  children,
}: Readonly<CompanyStageProps>) {
  return (
    <CeremonyStage
      length={COMPANY_LENGTH}
      target={target}
      settle="morph"
      onFrame={onFrame}
      paint={companyPainter}
      onDone={onDone}
    >
      {children}
    </CeremonyStage>
  );
}
