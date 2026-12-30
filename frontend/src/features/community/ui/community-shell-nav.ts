import type { LucideIcon } from "lucide-react";
import {
  Activity,
  BookOpen,
  CalendarDays,
  Ellipsis,
  House,
  Lightbulb,
  Users,
  Waypoints,
} from "lucide-react";
import { createElement, type ReactNode } from "react";

import type { NavItem } from "@/components/patterns/nav-types";
import { isItemActive } from "@/components/patterns/shell-nav";
import type { ShellTab } from "@/components/patterns/ShellTabBar";
import {
  type ExpertiseViewMode,
  viewOf,
  viewPath,
} from "@/features/expertise/domain/expertise-view";

export interface CommunityNavAccess {
  health: boolean;
  curation: boolean;
  mentoring: boolean;
}

interface Place {
  readonly label: string;
  readonly path: string;
  readonly icon: LucideIcon;
  /** Paths whose pages belong to this place: they light it and name it as their parent. */
  readonly owns?: readonly string[];
}

const HOME: Place = { label: "Home", path: "", icon: House };
const PLACES: readonly Place[] = [
  {
    label: "Sessions",
    path: "schedule",
    icon: CalendarDays,
    owns: ["sessions", "series"],
  },
  {
    label: "Subjects",
    path: "expertise",
    icon: Waypoints,
    owns: ["learning"],
  },
  { label: "Library", path: "library", icon: BookOpen },
  { label: "Ideas", path: "backlog", icon: Lightbulb },
  {
    label: "People",
    path: "people",
    icon: Users,
    owns: ["mentoring", "settings/members"],
  },
];
const HEALTH: Place = { label: "Health", path: "health", icon: Activity };

/** How many places the bottom bar shows before the rest goes behind "More". */
const IN_REACH = 4;
const BEFORE_CAPTURE = 3;

/** The places of a community, in the order they are asked for. */
export function communityPlaces(
  base: string,
  access: Pick<CommunityNavAccess, "health">,
): NavItem[] {
  const to = (path: string) => (path === "" ? base : `${base}/${path}`);
  return [HOME, ...PLACES, ...(access.health ? [HEALTH] : [])].map(
    ({ label, path, icon, owns }) => ({
      to: to(path),
      label,
      icon: createElement(icon, { size: 20, "aria-hidden": true }),
      ...(path === "" ? { end: true } : {}),
      ...(owns === undefined ? {} : { owns: owns.map(to) }),
    }),
  );
}

export function communityTabs(
  places: readonly NavItem[],
  pathname: string,
): ShellTab[] {
  const rest = places.slice(IN_REACH);
  return [
    ...places.slice(0, IN_REACH).map((place) => ({
      kind: "link" as const,
      to: place.to,
      icon: place.icon,
      label: place.label,
      end: place.end ?? false,
      owns: place.owns ?? [],
    })),
    {
      kind: "menu",
      key: "more",
      icon: createElement(Ellipsis, { size: 20, "aria-hidden": true }),
      label: "More",
      isActive: rest.some((place) => isItemActive(place, pathname)),
      sheetTitle: "More",
      groups: [{ label: "More", items: rest }],
    },
  ];
}

/** Capture stands in the middle of the bar, after the third place. */
export function withCapture(
  tabs: readonly ShellTab[],
  capture: ReactNode,
): ShellTab[] {
  return [
    ...tabs.slice(0, BEFORE_CAPTURE),
    { kind: "action", key: "capture", action: capture },
    ...tabs.slice(BEFORE_CAPTURE),
  ];
}

/** The place a page below it belongs to. */
export function placeOf(
  places: readonly NavItem[],
  pathname: string,
): NavItem | undefined {
  return places.find(
    (place) => place.end !== true && isItemActive(place, pathname),
  );
}

export interface SubPlace {
  readonly to: string;
  readonly label: string;
  readonly current: boolean;
}

interface Whereabouts {
  readonly pathname: string;
  readonly search: string;
}

/** The three views of the subjects share one path and tell themselves apart by the query. */
function subjectPlaces(base: string, at: Whereabouts): SubPlace[] {
  const params = new URLSearchParams(at.search);
  const open = at.pathname === `${base}/expertise` ? viewOf(params) : null;
  const view = (mode: ExpertiseViewMode, label: string) => ({
    to: viewPath(base, mode, params),
    label,
    current: open === mode,
  });
  return [
    view("subjects", "Subjects"),
    view("search", "Who knows"),
    view("map", "Map"),
  ];
}

/** The pages that share one place, for the place the reader is in; empty on every other page. */
export function subPlaces(
  base: string,
  access: CommunityNavAccess,
  at: Whereabouts,
): SubPlace[] {
  const page = (path: string, label: string): SubPlace => ({
    to: `${base}/${path}`,
    label,
    current: at.pathname === `${base}/${path}`,
  });
  const subjects = [
    ...subjectPlaces(base, at),
    page("learning", "Want to learn"),
    ...(access.curation ? [page("expertise/curation", "Curation")] : []),
  ];
  const people = [
    page("people", "Members"),
    ...(access.mentoring ? [page("mentoring", "Mentoring")] : []),
  ];
  const shown = [subjects, people].find((pages) =>
    pages.some(({ current }) => current),
  );
  return shown === undefined || shown.length < 2 ? [] : shown;
}
