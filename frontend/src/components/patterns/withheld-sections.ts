import { createContext } from "react";

/** The paths of organization settings sections that do not apply here, whoever asks. */
export const WithheldSections = createContext<ReadonlySet<string>>(new Set());
