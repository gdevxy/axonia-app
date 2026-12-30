import { describe, expect, it } from "vitest";

import {
  CANNOT_RUN_HERE,
  KNOWN_SESSION_LOSS_CLAIMS,
  REFUSED_ATTEMPT_LEAVES_A_USER,
  SESSION_LOSS_VOCABULARY,
} from "@/cloud/features/sso/ui/steps/TestStep.test-helpers";

/**
 * The guard's own guard. `TestStep.test.tsx` asserts the shipped copy matches none of these
 * patterns; nothing there would notice if the list were emptied or its patterns broken, because
 * an absence is what it is looking for either way.
 */
describe("the retracted session warning", () => {
  it("recognizes every phrasing that has escaped this list before", () => {
    expect(SESSION_LOSS_VOCABULARY.length).toBeGreaterThanOrEqual(8);
    expect(KNOWN_SESSION_LOSS_CLAIMS.length).toBeGreaterThanOrEqual(8);

    for (const claim of KNOWN_SESSION_LOSS_CLAIMS) {
      expect(
        SESSION_LOSS_VOCABULARY.some((pattern) => pattern.test(claim)),
      ).toBe(true);
    }
  });

  // A blocklist wide enough to catch everything would take these too, and the step would be
  // unable to say the one true thing it has to say.
  it("leaves the copy the step is required to carry alone", () => {
    for (const sanctioned of [CANNOT_RUN_HERE, REFUSED_ATTEMPT_LEAVES_A_USER]) {
      expect(
        SESSION_LOSS_VOCABULARY.some((pattern) => pattern.test(sanctioned)),
      ).toBe(false);
    }
  });
});
