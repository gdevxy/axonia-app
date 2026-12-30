import {
  type ReactNode,
  useCallback,
  useEffect,
  useRef,
  useState,
  useSyncExternalStore,
} from "react";

import { UNBORN } from "@/components/nerve/nerve-data";
import type { NerveRenderer } from "@/components/nerve/nerve-renderer";
import { NerveStore } from "@/components/nerve/nerve-store";
import { StillNerve } from "@/components/nerve/StillNerve";
import { useHeldContext } from "@/components/nerve/use-held-context";
import { NerveContext } from "@/components/nerve/use-nerve";
import { useMediaQuery } from "@/lib/use-media-query";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

/** Asks for the renderer only once the page has painted, so the picture never delays the text. */
function afterFirstPaint(work: () => void): () => void {
  const frame = requestAnimationFrame(() => {
    timer = window.setTimeout(work, 0);
  });
  let timer = 0;
  return () => {
    cancelAnimationFrame(frame);
    window.clearTimeout(timer);
  };
}

const SOFT_EDGE = 160;

/** The edge of a picture that moved up softens, so it never ends in a line. */
function moveUp({ style }: HTMLElement, lift: number): void {
  style.transform = lift === 0 ? "" : `translateY(${String(-lift)}px)`;
  style.maskImage =
    lift === 0
      ? ""
      : `linear-gradient(to top, transparent, black ${String(Math.min(lift, SOFT_EDGE))}px)`;
}

function NerveCanvas({
  store,
  drawable,
}: Readonly<{ store: NerveStore; drawable: boolean }>) {
  const frameRef = useRef<HTMLDivElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const rendererRef = useRef<NerveRenderer | null>(null);
  const [ready, setReady] = useState(false);
  const wanted = useSyncExternalStore(
    store.subscribe,
    () => store.scene() !== null,
    () => false,
  );
  const held = useHeldContext(canvasRef, store);
  // Asked for once a page wants it, so settings and sign-in never fetch the engine.
  const [asked, setAsked] = useState(false);
  const asks = held && (asked || wanted);
  if (asks !== asked) setAsked(asks);
  const visible = ready && wanted;
  const dark = useIsDarkTheme();
  const still = useMediaQuery("(prefers-reduced-motion: reduce)");
  const look = useRef({ dark, still });
  const seen = useRef({ visible: false, light: 1 });

  const allow = useCallback(() => {
    const { visible: shown, light } = seen.current;
    rendererRef.current?.allow(shown && light > 0 && !document.hidden);
  }, []);

  useEffect(() => {
    look.current = { dark, still };
    rendererRef.current?.dress(look.current);
  }, [dark, still]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!asked || canvas === null || !store.drawable()) return;
    let left = false;
    let release = () => {};
    const start = async () => {
      const [{ NerveRenderer: Renderer }, { followReader }] = await Promise.all(
        [
          import("@/components/nerve/nerve-renderer"),
          import("@/components/nerve/follow-reader"),
        ],
      );
      if (left) return;
      const renderer = new Renderer(
        canvas,
        store.scene() ?? {
          data: UNBORN,
          view: { kind: "hint" },
          highlight: null,
        },
        look.current,
        store.emitFrame,
      );
      rendererRef.current = renderer;
      store.attach(renderer);
      const resizes = new ResizeObserver(() => renderer.resize());
      resizes.observe(canvas);
      const releaseReader = followReader(renderer, canvas);
      document.addEventListener("visibilitychange", allow);
      setReady(true);
      release = () => {
        resizes.disconnect();
        releaseReader();
        document.removeEventListener("visibilitychange", allow);
        store.attach(null);
        renderer.dispose();
        rendererRef.current = null;
        setReady(false);
      };
    };
    const cancel = afterFirstPaint(() => {
      start().catch(() => {
        if (!left) store.draws(false);
      });
    });
    return () => {
      left = true;
      cancel();
      release();
    };
  }, [store, asked, allow]);

  useEffect(
    () =>
      store.onDim((light) => {
        const { current } = frameRef;
        if (current !== null) current.style.opacity = String(light);
        seen.current.light = light;
        allow();
      }),
    [store, allow],
  );

  useEffect(
    () =>
      store.onLift((lift) => {
        if (frameRef.current !== null) moveUp(frameRef.current, lift);
      }),
    [store],
  );

  useEffect(() => {
    seen.current.visible = visible;
    allow();
  }, [visible, allow]);

  return (
    <div ref={frameRef} className="pointer-events-none fixed inset-0 -z-10">
      {!drawable && <StillNerve store={store} />}
      <canvas
        ref={canvasRef}
        aria-hidden
        data-testid="nerve"
        data-visible={visible}
        className="pointer-events-none size-full opacity-0 transition-opacity duration-700 data-[visible=true]:opacity-100"
      />
    </div>
  );
}

/** Holds the one canvas every page inside it draws on. */
export function NerveStage({ children }: Readonly<{ children: ReactNode }>) {
  const [store] = useState(() => new NerveStore());
  const drawable = useSyncExternalStore(
    store.subscribe,
    store.drawable,
    () => false,
  );
  return (
    <NerveContext value={store}>
      {/* Its own stacking context, so the picture lies on the page's ground and under everything else. */}
      <div className="isolate h-full" data-undrawn={drawable ? undefined : ""}>
        <NerveCanvas store={store} drawable={drawable} />
        {children}
      </div>
    </NerveContext>
  );
}
