import { Suspense, useCallback, useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";

import { Announcement } from "@/components/patterns/Announcement";
import { StageBackdrop } from "@/components/patterns/ceremony/StageBackdrop";
import { PreviewFrame, PreviewTitle } from "@/components/patterns/PreviewFrame";
import { Button } from "@/components/ui/Button";
import { cn } from "@/lib/cn";
import { useMediaQuery } from "@/lib/use-media-query";

import { CompanyHome, type HousedCommunity } from "./CompanyHome";
import { LazyCompanyStage } from "./lazy-company-stage";

const WHO_GETS_IN = "Only invited people can get in.";

/** What the new company looks like, and how it came to be unless motion is to be spared. */
export function CompanyCeremony({
  companyName,
  community,
}: Readonly<{ companyName: string; community: HousedCommunity }>) {
  const navigate = useNavigate();
  const target = useRef<HTMLDivElement>(null);
  const [isOver, setIsOver] = useState(false);
  const reduced = useMediaQuery("(prefers-reduced-motion: reduce)");
  const [isCovered, setIsCovered] = useState(false);
  const playing = !isOver && !reduced;
  const wayIn = useRef<HTMLButtonElement>(null);
  useEffect(() => wayIn.current?.focus(), []);
  const finish = useCallback(() => setIsOver(true), []);
  const cover = useCallback(() => setIsCovered(true), []);
  const untilCovered = playing && !isCovered && "opacity-0";
  const title = `${companyName} has a home`;
  const home = <CompanyHome companyName={companyName} community={community} />;

  return (
    <PreviewFrame>
      <div ref={target} className={cn("w-full", playing && "invisible")}>
        {home}
      </div>
      <div className={cn("flex flex-col items-start gap-6", untilCovered)}>
        <PreviewTitle>{title}</PreviewTitle>
        <p className="text-muted-foreground text-lg">{WHO_GETS_IN}</p>
        <Button
          size="lg"
          ref={wayIn}
          onPress={() => void navigate("/communities", { replace: true })}
        >
          Go inside
        </Button>
      </div>
      <Announcement text={`${title}. ${WHO_GETS_IN}`} />
      {playing && (
        <StageBackdrop onCovered={cover}>
          <Suspense fallback={null}>
            <LazyCompanyStage target={target} onDone={finish}>
              {home}
            </LazyCompanyStage>
          </Suspense>
        </StageBackdrop>
      )}
    </PreviewFrame>
  );
}
