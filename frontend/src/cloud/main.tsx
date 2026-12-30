import "@/boot";
import "@/cloud/styles/cloud.css";

import { StrictMode } from "react";
import { createRoot } from "react-dom/client";

import App from "@/App";
import { cloudEdition } from "@/cloud/edition";
import { prepareCeremonyArrival } from "@/features/community/ui/ceremony/ceremony-arrival";
import { startTelemetry } from "@/telemetry/faro";

prepareCeremonyArrival();

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <App edition={cloudEdition} />
  </StrictMode>,
);

// Deliberately last, and deliberately below the @/boot side-effect import above: this is a
// named import, which simple-import-sort is free to reorder, so it is kept in the sorted block
// under @/App where the sorter already wants it rather than anywhere it would have to be
// pinned. Loading Faro is itself deferred to the first idle callback - see telemetry/faro.ts for
// why that deferral is the whole point.
startTelemetry();
