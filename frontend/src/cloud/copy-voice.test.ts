import { describe, expect, it } from "vitest";

import { type Allowed, voiceOffenders } from "@/test/copy-voice";
import { TREE_WALK_TIMEOUT_MS } from "@/test/source-files";

// Marketing and legal address a reader by design, and their prose is contractual or
// feeds the prerender guards.
const SKIP_DIRS = ["cloud/features/marketing", "cloud/features/legal"];

const ALLOWED: ReadonlyArray<Allowed> = [
  // The coffee card is one person thanking another, not the product instructing its reader.
  // Scoped to this one line: every other surface still names nobody.
  {
    file: "cloud/features/coffee/ui/CoffeeCard.tsx",
    text: "If axonia made a session better, the next cup can be on you.",
  },
];

describe("copy voice in the Cloud edition", () => {
  it(
    "never addresses the reader as you, or speaks as we",
    () => {
      expect(
        voiceOffenders({ root: "cloud", skip: SKIP_DIRS, allowed: ALLOWED }),
      ).toEqual([]);
    },
    TREE_WALK_TIMEOUT_MS,
  );
});
