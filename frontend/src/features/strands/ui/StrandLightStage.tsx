import { type ReactNode, useEffect, useRef } from "react";

import { useNerveStore } from "@/components/nerve/use-nerve";
import { cn } from "@/lib/cn";

/** Clears the page out of the way while a light runs to the subject something was just added to. */
export function StrandLightStage({
  towards,
  children,
}: Readonly<{ towards: string | null; children: ReactNode }>) {
  const stageRef = useRef<HTMLDivElement>(null);
  const nerve = useNerveStore();
  const running = towards !== null;

  useEffect(() => {
    if (!running) return;
    const main = stageRef.current?.closest("main");
    nerve.scrolled(0);
    return () => nerve.scrolled(main?.scrollTop ?? 0);
  }, [nerve, running]);

  return (
    <>
      <div
        ref={stageRef}
        inert={running}
        className={cn(
          "transition-opacity duration-500",
          running && "opacity-0",
        )}
      >
        {children}
      </div>
      {running && (
        <p className="font-display text-foreground pointer-events-none fixed inset-x-4 bottom-[18dvh] text-center text-4xl font-semibold tracking-[-0.035em] md:text-5xl">
          Added to {towards}
        </p>
      )}
    </>
  );
}
