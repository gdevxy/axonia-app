import { hubSlug } from "./slug";

describe("hubSlug", () => {
  it("lowercases, strips accents and collapses separators", () => {
    // given
    const name = "Café  Practitioners!!";

    // when
    const actual = hubSlug(name);

    // then
    expect(actual).toBe("cafe-practitioners");
  });

  it("falls back for all-symbol names", () => {
    // given / when
    const actual = hubSlug("!!!");

    // then
    expect(actual).toBe("hub");
  });
});
