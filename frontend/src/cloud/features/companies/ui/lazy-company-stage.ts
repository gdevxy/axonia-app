import { preloadable } from "@/components/patterns/ceremony/preloadable";

import type { CompanyStageProps } from "./CompanyStage";

const companyStage = preloadable<CompanyStageProps>(() =>
  import("./CompanyStage").then((module) => module.CompanyStage),
);

export const LazyCompanyStage = companyStage.Component;
export const preloadCompanyStage = companyStage.preload;
