import { useCallback, useState } from "react";

import { useNerveStore } from "@/components/nerve/use-nerve";
import type { LightRun } from "@/features/strands/api/use-strand-run";

interface StrandLight {
  /** The subject the light is on its way to, while it is. */
  readonly towards: string | null;
  readonly send: (run: LightRun) => void;
}

export function useStrandLight(): StrandLight {
  const nerve = useNerveStore();
  const [towards, setTowards] = useState<string | null>(null);
  const send = useCallback(
    ({ name, ...way }: LightRun) => {
      setTowards(name);
      nerve.travel({ ...way, onArrival: () => setTowards(null) });
    },
    [nerve],
  );
  return { towards, send };
}
