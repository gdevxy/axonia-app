import {
  type Active,
  DndContext,
  DragOverlay,
  type DropAnimation,
  MouseSensor,
  type Over,
  TouchSensor,
  useSensor,
  useSensors,
} from "@dnd-kit/core";
import { type ReactNode, useRef, useState } from "react";

import {
  type Drop,
  dropOn,
  tagBeforeSubject,
} from "@/features/expertise/ui/curation/drop";
import { absorbKeyframes } from "@/features/expertise/ui/merge-helpers";
import { useMediaQuery } from "@/lib/use-media-query";

/** A press picks a tag, so only a real move starts a drag; a finger holds first, or it could not scroll. */
const MOUSE = { activationConstraint: { distance: 6 } };
const FINGER = { activationConstraint: { delay: 220, tolerance: 8 } };

const idOf = (held: Active | Over | null) =>
  held === null ? null : String(held.id);

function draggedTag(active: Active): string {
  const picked = dropOn(String(active.id));
  return picked?.kind === "merge" ? picked.into : "";
}

/** Lets tags be dragged onto subjects and onto each other. */
export function TagDrag({
  inHand,
  onLift,
  onDrop,
  children,
}: Readonly<{
  /** What follows the pointer. */
  inHand: ReactNode;
  /** A tag left its place, or, with null, is back. */
  onLift: (tag: string | null) => void;
  onDrop: (tag: string, drop: Drop) => void;
  children: ReactNode;
}>) {
  const sensors = useSensors(
    useSensor(MouseSensor, MOUSE),
    useSensor(TouchSensor, FINGER),
  );
  const isStill = useMediaQuery("(prefers-reduced-motion: reduce)");
  const [landing, setLanding] = useState<Drop["kind"] | "back">("back");
  const target = useRef<string | null>(null);

  const absorbed: DropAnimation = {
    duration: 380,
    easing: "cubic-bezier(0.55, 0, 0.85, 0.2)",
    keyframes: ({ transform, dragOverlay, droppableContainers }) =>
      absorbKeyframes(
        transform.initial,
        dragOverlay.rect,
        droppableContainers.get(target.current ?? "")?.rect.current ?? null,
      ),
  };
  const animation = {
    merge: { dropAnimation: absorbed },
    put: { dropAnimation: null },
    back: {},
  }[landing];

  function land(active: Active, over: Over | null) {
    const drop = dropOn(idOf(over));
    target.current = idOf(over);
    setLanding(drop?.kind ?? "back");
    onLift(null);
    if (drop !== null) onDrop(draggedTag(active), drop);
  }

  return (
    <DndContext
      sensors={sensors}
      collisionDetection={tagBeforeSubject}
      onDragStart={({ active }) => onLift(draggedTag(active))}
      onDragEnd={({ active, over }) => land(active, over)}
      onDragCancel={() => {
        setLanding("back");
        onLift(null);
      }}
    >
      {children}
      <DragOverlay {...(isStill ? { dropAnimation: null } : animation)}>
        {inHand}
      </DragOverlay>
    </DndContext>
  );
}
