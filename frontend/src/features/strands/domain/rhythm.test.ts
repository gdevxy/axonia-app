import { describe, expect, it } from "vitest";

import {
  type CommunityRhythm,
  organizationNerve,
  wovenStrands,
} from "@/features/strands/domain/rhythm";

const NOW = new Date("2027-01-10T09:00:00Z");
const rhythm = (
  name: string,
  months: CommunityRhythm["months"],
): CommunityRhythm => ({ communityId: 1, slug: name, name, months });

describe("organizationNerve", () => {
  it("runs one strand per community from the first month to this one, over the turn of the year", () => {
    expect(
      organizationNerve(
        [
          rhythm("Backend", [
            { month: "2026-11", sessions: 2 },
            { month: "2027-01", sessions: 1 },
          ]),
          rhythm("Frontend", []),
        ],
        NOW,
      ),
    ).toEqual({
      strands: ["Backend", "Frontend"],
      columns: [
        [2, 0],
        [0, 0],
        [1, 0],
      ],
      now: 2,
    });
  });

  it("reaches past this month for what is planned", () => {
    // when
    const nerve = organizationNerve(
      [
        rhythm("Backend", [
          { month: "2026-12", sessions: 1 },
          { month: "2027-02", sessions: 1 },
        ]),
      ],
      NOW,
    );

    // then
    expect(nerve?.columns).toHaveLength(3);
    expect(nerve?.now).toBe(1);
  });

  it("is none before anybody met", () => {
    expect(organizationNerve([rhythm("Backend", [])], NOW)).toBeNull();
    expect(organizationNerve([], NOW)).toBeNull();
  });
});

describe("wovenStrands", () => {
  const held = (name: string, sessions: number) =>
    rhythm(name, [{ month: "2026-11", sessions }]);

  it("gives every community that met a strand of its own", () => {
    // when
    const strands = wovenStrands(
      [held("Backend", 4), rhythm("Quiet", []), held("Data", 2)],
      16,
    );

    // then
    expect(
      strands.map(({ name, sessions, folded }) => [name, sessions, folded]),
    ).toEqual([
      ["Backend", 4, 1],
      ["Data", 2, 1],
    ]);
  });

  it("runs the ones that met least together past the limit", () => {
    // when
    const strands = wovenStrands(
      [held("A", 1), held("B", 9), held("C", 2), held("D", 7)],
      3,
    );

    // then
    expect(
      strands.map(({ name, sessions, folded }) => [name, sessions, folded]),
    ).toEqual([
      ["B", 9, 1],
      ["D", 7, 1],
      ["2 more", 3, 2],
    ]);
    expect(strands[2]?.months).toEqual([{ month: "2026-11", sessions: 3 }]);
  });
});
