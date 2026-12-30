import { describe, expect, it } from "vitest";

import { communityPlaces } from "@/features/community/ui/community-shell-nav";
import type { OnboardingStepKey } from "@/features/onboarding/domain/onboarding";
import { STEP_LABELS } from "@/features/onboarding/ui/step-labels";

const PLACE_OF: ReadonlyArray<readonly [OnboardingStepKey, string]> = [
  ["FIRST_SESSION", "/schedule"],
  ["LAST_HELD_SESSION", "/schedule"],
  ["NEXT_SESSION", "/schedule"],
  ["BACKLOG", "/backlog"],
  ["TOP_TOPIC", "/backlog"],
  ["LIBRARY", "/library"],
  ["MOST_LOVED_ARTIFACT", "/library"],
  ["HEALTH", "/health"],
];

describe("the getting-started steps", () => {
  it.each(PLACE_OF)("names %s as the menu names %s", (step, address) => {
    // when
    const place = communityPlaces("", { health: true }).find(
      ({ to }) => to === address,
    );

    // then
    expect(STEP_LABELS[step]).toBe(place?.label);
  });
});
