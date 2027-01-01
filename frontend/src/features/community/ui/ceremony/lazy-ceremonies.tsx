import { preloadable } from "@/components/patterns/ceremony/preloadable";
import type { HeroCeremonyProps } from "@/features/community/ui/ceremony/HeroCeremony";
import type { WelcomePreviewProps } from "@/features/community/ui/ceremony/WelcomePreview";

const heroCeremony = preloadable<HeroCeremonyProps>(() =>
  import("@/features/community/ui/ceremony/HeroCeremony").then(
    (module) => module.HeroCeremony,
  ),
);

const welcomePreview = preloadable<WelcomePreviewProps>(() =>
  import("@/features/community/ui/ceremony/WelcomePreview").then(
    (module) => module.WelcomePreview,
  ),
);

export const LazyHeroCeremony = heroCeremony.Component;
export const LazyWelcomePreview = welcomePreview.Component;
export const preloadHeroCeremony = heroCeremony.preload;
export const preloadWelcomePreview = welcomePreview.preload;
