import type { FocalPoint } from "@/features/community/domain/community";
import { focalPosition } from "@/features/community/ui/community-accent";
import { cn } from "@/lib/cn";

/** Eased, so a dark picture on a light card leaves no edge where it begins. */
const THINS_OUT =
  "[--thin:#000_40%,rgb(0_0_0/0.78)_54%,rgb(0_0_0/0.42)_70%,rgb(0_0_0/0.12)_86%,transparent] mask-[linear-gradient(to_bottom,var(--thin))] md:mask-[linear-gradient(to_left,var(--thin))]";

/** The guild's picture in the wide card: above the words on a phone, beside them on a wider page,
 *  and thinning out towards them either way. */
export function BandPicture({
  heroUrl,
  focus,
}: Readonly<{ heroUrl: string; focus: FocalPoint | null | undefined }>) {
  return (
    <div
      data-focal-frame
      data-ceremony-part="banner"
      className={cn(
        "relative aspect-3/1 overflow-hidden md:absolute md:inset-y-0 md:right-0 md:aspect-auto md:w-[55%]",
        THINS_OUT,
      )}
    >
      <img
        data-focal-image
        src={heroUrl}
        alt=""
        className="absolute inset-0 size-full object-cover"
        style={{ objectPosition: focalPosition(focus) }}
      />
    </div>
  );
}
