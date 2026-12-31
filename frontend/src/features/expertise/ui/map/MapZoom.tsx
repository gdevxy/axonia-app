import { ZoomIn, ZoomOut } from "lucide-react";

import { IconButton } from "@/components/ui/IconButton";
import {
  clampZoom,
  ZOOM_MAX,
  ZOOM_MIN,
  ZOOM_STEP,
} from "@/features/expertise/ui/map/map-zoom";
import { cn } from "@/lib/cn";

const PRESS = ZOOM_STEP ** 2;

/** The wheel zooms too, but a wheel is not a keyboard. */
export function MapZoom({
  zoom,
  onZoom,
  className,
}: Readonly<{
  zoom: number;
  onZoom: (next: number) => void;
  className: string;
}>) {
  return (
    <div className={cn("absolute flex items-center gap-1", className)}>
      <IconButton
        label="Zoom out"
        isDisabled={zoom <= ZOOM_MIN}
        onPress={() => onZoom(clampZoom(zoom / PRESS))}
      >
        <ZoomOut />
      </IconButton>
      <IconButton
        label="Zoom in"
        isDisabled={zoom >= ZOOM_MAX}
        onPress={() => onZoom(clampZoom(zoom * PRESS))}
      >
        <ZoomIn />
      </IconButton>
    </div>
  );
}
