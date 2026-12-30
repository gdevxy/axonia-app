import { Suspense, useEffect, useRef, useState } from "react";
import { useParams } from "react-router-dom";

import { StageBackdrop } from "@/components/patterns/ceremony/StageBackdrop";
import { PageHeader } from "@/components/patterns/PageHeader";
import { Button } from "@/components/ui/Button";
import { useCommunity } from "@/features/community/api/use-communities";
import {
  useAddAsset,
  useRemoveAsset,
  useSetAccent,
  useSetFocalPoint,
} from "@/features/community/api/use-look-and-feel";
import { useManagementAccess } from "@/features/community/api/use-management-access";
import type { LookAndFeelAsset } from "@/features/community/domain/community-gateway";
import {
  LazyWelcomePreview,
  preloadWelcomePreview,
} from "@/features/community/ui/ceremony/lazy-ceremonies";
import { useCommunityCrumbs } from "@/features/community/ui/community-chrome";
import { CommunityHeroCard } from "@/features/community/ui/CommunityHeroCard";
import { FocalPointControl } from "@/features/community/ui/FocalPointControl";
import { HeroAmbientField } from "@/features/community/ui/HeroAmbientField";
import {
  AccentControl,
  BadgeEditZone,
  BannerEditZone,
} from "@/features/community/ui/look-and-feel-controls";
import { OrganizerPage } from "@/features/community/ui/OrganizerPage";
import { serverMessage } from "@/lib/server-message";

const IMAGE_ERROR = "Image could not be saved.";

function ImageError({ error }: Readonly<{ error: unknown }>) {
  if (error == null) {
    return null;
  }
  return (
    <p role="alert" className="text-danger-ink text-sm">
      {serverMessage(error) ?? IMAGE_ERROR}
    </p>
  );
}

export function LookAndFeelEditor() {
  const [previewing, setPreviewing] = useState(false);
  const card = useRef<HTMLDivElement>(null);
  useEffect(preloadWelcomePreview, []);
  const { slug = "" } = useParams();
  const access = useManagementAccess(slug);
  const query = useCommunity(slug);
  const setAccent = useSetAccent(slug);
  const addAsset = useAddAsset(slug);
  const removeAsset = useRemoveAsset(slug);
  const setFocalPoint = useSetFocalPoint(slug);
  useCommunityCrumbs([{ label: "Look and feel" }]);
  const add = (asset: LookAndFeelAsset, file: File) => {
    removeAsset.reset();
    addAsset.mutate({ asset, file });
  };
  const remove = (asset: LookAndFeelAsset) => {
    addAsset.reset();
    removeAsset.mutate(asset);
  };

  return (
    <OrganizerPage
      isOrganizer={access.lookAndFeel}
      query={query}
      errorText="Could not load this community."
    >
      {(community) => {
        const busy =
          addAsset.isPending ||
          removeAsset.isPending ||
          setFocalPoint.isPending;
        return (
          <section className="flex flex-col gap-10">
            <PageHeader
              title="Look and feel"
              description="Give this community a face. Changes apply immediately."
              action={
                <Button variant="secondary" onPress={() => setPreviewing(true)}>
                  Preview welcome
                </Button>
              }
            />
            <div ref={card}>
              <CommunityHeroCard
                community={community}
                editing
                backdrop={
                  previewing ? undefined : (
                    <HeroAmbientField community={community} />
                  )
                }
                bannerOverlay={
                  <BannerEditZone
                    hasImage={community.heroUrl != null}
                    busy={busy}
                    onAdd={(file) => add("hero", file)}
                    onRemove={() => remove("hero")}
                    reposition={
                      community.heroUrl != null && (
                        <FocalPointControl
                          value={community.heroFocus}
                          isDisabled={busy}
                          onCommit={(focus) =>
                            setFocalPoint.mutateAsync({ asset: "hero", focus })
                          }
                        />
                      )
                    }
                  />
                }
                badgeOverlay={
                  <BadgeEditZone
                    hasImage={community.badgeUrl != null}
                    busy={busy}
                    onAdd={(file) => add("badge", file)}
                    onRemove={() => remove("badge")}
                    reposition={
                      community.badgeUrl != null && (
                        <FocalPointControl
                          value={community.badgeFocus}
                          isDisabled={busy}
                          onCommit={(focus) =>
                            setFocalPoint.mutateAsync({ asset: "badge", focus })
                          }
                        />
                      )
                    }
                  />
                }
                cornerControl={
                  <div className="absolute right-4 bottom-4">
                    <AccentControl
                      value={community.accentColor}
                      onChange={(value) => setAccent.mutate(value)}
                    />
                  </div>
                }
                footer={
                  <p className="text-muted-foreground pr-28 text-sm">
                    Banner: up to 5&nbsp;MB · Logo: up to 2&nbsp;MB · PNG, JPEG,
                    WebP
                  </p>
                }
              />
            </div>
            <ImageError error={addAsset.error ?? removeAsset.error} />
            {previewing && (
              <StageBackdrop>
                <Suspense fallback={null}>
                  <LazyWelcomePreview
                    community={community}
                    target={card}
                    onDone={() => setPreviewing(false)}
                  />
                </Suspense>
              </StageBackdrop>
            )}
          </section>
        );
      }}
    </OrganizerPage>
  );
}
