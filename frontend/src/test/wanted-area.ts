import type {
  MemberFace,
  WantedArea,
} from "@/features/learning/domain/learning";

export function memberFace(displayName: string): MemberFace {
  return {
    userId: displayName.toLowerCase().replaceAll(" ", "-"),
    displayName,
    avatarUrl: null,
  };
}

/** An area one person wants to learn and nobody can be asked about, but for what a test says otherwise. */
export function wantedArea(
  tag: string,
  overrides: Partial<WantedArea> = {},
): WantedArea {
  return {
    tag,
    learners: 1,
    canBeAsked: 0,
    learnerFaces: [],
    open: [],
    openCount: 0,
    ...overrides,
  };
}
