import { Coffee } from "lucide-react";

import type { AccountMenuItem } from "@/edition";

import { COFFEE_LABEL, COFFEE_URL } from "./domain/coffee";

export const coffeeMenuItem: AccountMenuItem = {
  id: "coffee",
  label: COFFEE_LABEL,
  href: COFFEE_URL,
  icon: Coffee,
};
