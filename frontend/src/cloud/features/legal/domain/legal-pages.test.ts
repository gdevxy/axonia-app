import { describe, expect, it } from "vitest";

import { LEGAL_PAGES } from "./legal-pages";

describe("the legal pages", () => {
  it.each(LEGAL_PAGES)(
    "$slug carries an effective date the document can print",
    ({ effectiveDate }) => {
      expect(effectiveDate).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    },
  );
});
