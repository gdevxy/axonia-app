import { expect, it } from "vitest";

import { coffeeMenuItem } from "./menu-item";

it("leads to the page a coffee is bought on", () => {
  expect(coffeeMenuItem.label).toBe("Buy me a coffee");
  expect(coffeeMenuItem.href).toBe("https://buymeacoffee.com/gdevxy");
});
