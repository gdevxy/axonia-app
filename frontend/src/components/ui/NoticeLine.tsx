import { X } from "lucide-react";
import {
  createContext,
  type ReactNode,
  use,
  useCallback,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
  useSyncExternalStore,
} from "react";
import { useLocation } from "react-router-dom";

import { Button } from "@/components/ui/Button";
import { IconButton } from "@/components/ui/IconButton";
import {
  NO_NOTICES,
  type Notice,
  type Notices,
  noticeStore,
} from "@/components/ui/notice-queue";
import { cn } from "@/lib/cn";

function useNotices(): Notices {
  return useSyncExternalStore(
    noticeStore.subscribe,
    noticeStore.read,
    () => NO_NOTICES,
  );
}

/** A notice belongs to the page it was raised on. */
function useClearOnLeaving(): void {
  const { pathname } = useLocation();
  const shown = useRef(pathname);
  useEffect(() => {
    if (shown.current === pathname) return;
    shown.current = pathname;
    noticeStore.leavePage();
  }, [pathname]);
}

function VisibleNotice({
  notice,
  className,
}: Readonly<{ notice: Notice; className?: string | undefined }>) {
  const { id, title, tone, action } = notice;
  const dismiss = () => noticeStore.dismiss(id);
  return (
    <div
      data-testid="notice"
      className={cn(
        "flex min-h-12 shrink-0 items-center gap-3 py-1.5",
        tone === "error"
          ? "text-danger-ink bg-[color-mix(in_srgb,var(--danger)_10%,var(--background))]"
          : "bg-surface-sunken text-foreground",
        className,
      )}
    >
      <span className="min-w-0 flex-1">{title}</span>
      {action !== undefined && (
        <Button
          variant="ghost"
          size="sm"
          onPress={() => {
            action.onPress();
            dismiss();
          }}
        >
          {action.label}
        </Button>
      )}
      <IconButton label="Dismiss" onPress={dismiss}>
        <X size={16} aria-hidden />
      </IconButton>
    </div>
  );
}

/**
 * Both live regions stand from the start, because a region that arrives together with its text is
 * not announced. Each notice is a new node in them, or the same words said twice would be read once.
 * They carry no role: a page asks for its one alert or status and must not find these empty ones.
 */
function LiveRegions({ notices }: Readonly<{ notices: Notices }>) {
  const { lasting, passing, spoken } = notices;
  const inTone = (tone: Notice["tone"]) =>
    [lasting, passing].map(
      (notice) =>
        notice?.tone === tone && (
          <VisibleNotice
            key={notice.id}
            notice={notice}
            className="px-4 md:px-6 lg:px-8"
          />
        ),
    );
  return (
    <>
      <div aria-live="assertive">{inTone("error")}</div>
      <div aria-live="polite">
        {inTone("neutral")}
        {spoken !== null && (
          <span key={spoken.id} className="sr-only">
            {spoken.title}
          </span>
        )}
      </div>
    </>
  );
}

/** Tells the frame that a page shows the notices itself; hands back the way to stop. */
const TakeOver = createContext<() => () => void>(() => () => undefined);

/** One line in the flow of a page, never over it, at the place the page gives it. */
export function NoticeLine() {
  const takeOver = use(TakeOver);
  useLayoutEffect(takeOver, [takeOver]);
  useClearOnLeaving();
  return (
    <div className="relative z-10 shrink-0">
      <LiveRegions notices={useNotices()} />
    </div>
  );
}

const ROOM = "--notice-room";

/** Keeps the room above the page that the line at the top of the window takes. */
function useRoomAbovePage() {
  const line = useRef<HTMLDivElement>(null);
  useLayoutEffect(() => {
    const box = line.current;
    if (box === null) return undefined;
    const { style } = document.documentElement;
    const keep = () => style.setProperty(ROOM, `${String(box.offsetHeight)}px`);
    keep();
    const resizes = new ResizeObserver(keep);
    resizes.observe(box);
    return () => {
      resizes.disconnect();
      style.removeProperty(ROOM);
    };
  }, []);
  return line;
}

function WindowLine({ notices }: Readonly<{ notices: Notices }>) {
  const line = useRoomAbovePage();
  useClearOnLeaving();
  return (
    <div ref={line} className="bg-background fixed inset-x-0 top-0 z-30">
      <LiveRegions notices={notices} />
    </div>
  );
}

/**
 * Around every page, so that a notice is seen on each of them: at the top of the window, unless the
 * page has a line of its own.
 */
export function NoticeFrame({ children }: Readonly<{ children: ReactNode }>) {
  const [ownLines, setOwnLines] = useState(0);
  const notices = useNotices();
  const takeOver = useCallback(() => {
    setOwnLines((count) => count + 1);
    return () => setOwnLines((count) => count - 1);
  }, []);
  return (
    <TakeOver value={takeOver}>
      <WindowLine notices={ownLines > 0 ? NO_NOTICES : notices} />
      {children}
    </TakeOver>
  );
}

/** The same failure inside an open dialog, which covers the line on the page. */
export function DialogNotice() {
  const { passing } = useNotices();
  return (
    <div aria-live="assertive" className="empty:hidden">
      {passing?.tone === "error" && (
        <VisibleNotice
          key={passing.id}
          notice={passing}
          className="rounded-md px-4"
        />
      )}
    </div>
  );
}
