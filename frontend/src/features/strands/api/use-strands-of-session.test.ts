import { renderHook } from "@testing-library/react";
import { expect, it, vi } from "vitest";

import { useStrands } from "@/features/strands/api/use-strands";
import { useStrandsOfSession } from "@/features/strands/api/use-strands-of-session";

vi.mock("@/features/strands/api/use-strands", () => ({ useStrands: vi.fn() }));

const find = () =>
  renderHook(() => useStrandsOfSession("guild")).result.current;

it("puts the strand a session spoke most about first", () => {
  // given
  vi.mocked(useStrands).mockReturnValue({
    data: {
      strands: [{}, {}, {}],
      sessions: [
        {
          id: 7,
          talks: [
            { strand: 0, count: 1 },
            { strand: 2, count: 3 },
          ],
        },
      ],
    },
  } as never);

  // when
  const strandsOf = find();

  // then
  expect(strandsOf(7)).toEqual([
    { index: 2, count: 3 },
    { index: 0, count: 3 },
  ]);
  expect(strandsOf(8)).toEqual([]);
  expect(strandsOf(null)).toEqual([]);
});

it("finds nothing while the strands are on their way", () => {
  // given
  vi.mocked(useStrands).mockReturnValue({ data: undefined } as never);

  // when / then
  expect(find()(7)).toEqual([]);
});
