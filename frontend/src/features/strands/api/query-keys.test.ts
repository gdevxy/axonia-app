import { hashKey } from "@tanstack/react-query";
import { expect, it } from "vitest";

import { strandsKeys } from "@/features/strands/api/query-keys";

it("keeps a guild called rhythm apart from the organization's rhythm", () => {
  expect(hashKey(strandsKeys.community("rhythm"))).not.toBe(
    hashKey(strandsKeys.rhythm()),
  );
});
