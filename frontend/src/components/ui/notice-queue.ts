export interface NoticeAction {
  label: string;
  onPress: () => void;
}

export interface Notice {
  readonly id: number;
  readonly title: string;
  readonly tone: "neutral" | "error";
  readonly action?: NoticeAction;
  /** Stays through a change of page, until whoever raised it withdraws it. */
  readonly lasting?: boolean;
}

/** One place for each kind, so that none of them takes the place of another. */
export interface Notices {
  readonly lasting: Notice | null;
  /** The last thing said that everybody sees. */
  readonly passing: Notice | null;
  /** The last thing only a screen reader is told, because the page shows it. */
  readonly spoken: Notice | null;
}

export const NO_NOTICES: Notices = {
  lasting: null,
  passing: null,
  spoken: null,
};

let current = NO_NOTICES;
let nextId = 1;
const listeners = new Set<() => void>();

function set(notices: Notices): void {
  current = notices;
  for (const listener of listeners) listener();
}

function placed(notice: Notice): Partial<Notices> {
  if (notice.lasting === true) return { lasting: notice };
  const seen = notice.tone === "error" || notice.action !== undefined;
  return seen ? { passing: notice, spoken: null } : { spoken: notice };
}

function dismiss(id: number): void {
  const kept = (notice: Notice | null) => (notice?.id === id ? null : notice);
  set({
    lasting: kept(current.lasting),
    passing: kept(current.passing),
    spoken: kept(current.spoken),
  });
}

export const noticeStore = {
  subscribe: (listener: () => void): (() => void) => {
    listeners.add(listener);
    return () => listeners.delete(listener);
  },
  read: () => current,
  clear: () => set(NO_NOTICES),
  dismiss,
  /** Clears what belonged to the page that was just left. */
  leavePage: () => set({ ...NO_NOTICES, lasting: current.lasting }),
  /** Raises a notice and hands back the way to withdraw it. */
  raise(notice: Omit<Notice, "id">): () => void {
    const id = nextId++;
    set({ ...current, ...placed({ ...notice, id }) });
    return () => dismiss(id);
  },
};

/** States a failure until it is dismissed, replaced or left behind. */
export function notifyError(title: string): void {
  noticeStore.raise({ title, tone: "error" });
}

/** Tells a screen reader what the page already shows; with an action, everybody sees it. */
export function notify(title: string, action?: NoticeAction): void {
  noticeStore.raise({
    title,
    tone: "neutral",
    ...(action === undefined ? {} : { action }),
  });
}
