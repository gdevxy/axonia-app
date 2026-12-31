import type { Rgb } from "@/components/nerve/spectrum";
import {
  type Aim,
  type Box,
  heldInFrame,
  lensOf,
  type Pan,
  panTo,
  RESTING,
  STEEPEST,
  turnTo,
} from "@/features/expertise/ui/map/ball-camera";
import { type Fibres, spin } from "@/features/expertise/ui/map/ball-fibres";
import type { BallGraph } from "@/features/expertise/ui/map/ball-graph";
import type { Place } from "@/features/expertise/ui/map/ball-layout";
import {
  type Attention,
  easeTones,
  EVERYTHING,
  fibreTones,
  tieTones,
} from "@/features/expertise/ui/map/ball-light";
import type { BallPainter } from "@/features/expertise/ui/map/ball-painter";
import type { KnotStage } from "@/features/expertise/ui/map/knot-stage";
import { rendererPixelRatio } from "@/lib/webgl-support";

export interface Wanted {
  readonly round: boolean;
  readonly zoom: number;
  readonly box: Box;
  readonly attention: Attention;
  readonly still: boolean;
  readonly dark: boolean;
}

/** Radians a second while nobody touches the ball. */
const DRIFT = 0.07;
const TURN_PER_PIXEL = 0.0062;
const EASE = 0.1;
const GLIDE = 0.93;
/** A hand that rests before it lets go flings nothing. */
const HELD_GLIDE = 0.8;
const GLIDE_ENDS = 0.0004;
const SETTLED = 0.0006;
const FACED = 0.01;
/** Pixels from where a plane is brought to. */
const ARRIVED = 0.5;
const LONGEST_FRAME = 0.05;
const NOWHERE: Box = { width: 1, height: 1, covered: 0 };

const NOTHING: Wanted = {
  round: true,
  zoom: 1,
  box: NOWHERE,
  attention: EVERYTHING,
  still: false,
  dark: true,
};

/** Moves the picture frame by frame towards what is wanted of it, and draws it. */
export class BallMotion {
  private aim: Aim = RESTING;
  private covered = 0;
  private wanted: Wanted = NOTHING;
  private facing: Pick<Aim, "yaw" | "pitch"> | null = null;
  private bringing: Pan | null = null;
  private hidden = false;
  private glide = 0;
  private held = false;
  private graph: BallGraph = { knots: [], ties: [] };
  private places: readonly Place[] = [];
  private fibres: Fibres = { count: 0, data: new Float32Array(), tieOf: [] };
  private tones = new Float32Array();
  private toneGoals: readonly number[] = [];
  private started = false;
  private last: number | null = null;
  private frame: number | null = null;

  constructor(
    private readonly stage: KnotStage,
    private readonly painter: BallPainter | null,
  ) {}

  show(
    graph: BallGraph,
    places: readonly Place[],
    colours: readonly Rgb[],
  ): void {
    this.graph = graph;
    this.places = places;
    this.fibres = spin(graph, places, colours);
    this.painter?.load(this.fibres);
    this.tones = new Float32Array(this.fibres.count);
    this.light();
    easeTones(this.tones, this.toneGoals, true);
    this.painter?.tone(this.tones);
    this.wake();
  }

  want(wanted: Wanted): void {
    if (!this.started) {
      this.started = true;
      this.covered = wanted.box.covered;
      this.aim = {
        ...this.aim,
        round: wanted.round ? 1 : 0,
        zoom: wanted.zoom,
      };
    }
    if (wanted.round !== this.wanted.round) {
      this.aim = { ...this.aim, panX: 0, panY: 0 };
      this.facing = null;
      this.bringing = null;
    }
    this.wanted = wanted;
    this.light();
    this.wake();
  }

  private light(): void {
    const { attention } = this.wanted;
    this.toneGoals = fibreTones(
      this.fibres.tieOf,
      tieTones(this.graph, attention),
      attention,
    );
  }

  /** Follows the hand: a ball turns under it, a plane is carried along as far as it leaves the frame. */
  drag(dx: number, dy: number): void {
    this.facing = null;
    this.bringing = null;
    if (this.wanted.round) {
      const turn = TURN_PER_PIXEL / Math.max(1, this.wanted.zoom);
      this.glide = this.wanted.still ? 0 : dx * turn;
      this.aim = {
        ...this.aim,
        yaw: this.aim.yaw + dx * turn,
        pitch: Math.max(
          -STEEPEST,
          Math.min(STEEPEST, this.aim.pitch + dy * turn),
        ),
      };
    } else {
      this.aim = {
        ...this.aim,
        panX: this.aim.panX + dx / this.aim.zoom,
        panY: this.aim.panY + dy / this.aim.zoom,
      };
    }
    this.wake();
  }

  hold(held: boolean): void {
    this.held = held;
    if (held) this.glide = 0;
    this.wake();
  }

  /** Brings a knot to the front of the ball, or the plane along until the knot is in its middle. */
  face(place: number): void {
    const target = this.places[place];
    if (target === undefined) return;
    this.glide = 0;
    if (this.wanted.round) {
      this.facing = turnTo(target.ball, this.aim.yaw);
    } else {
      this.bringing = panTo(target.flat, this.wanted.box);
    }
    this.wake();
  }

  /** Rests while nobody can see the picture. */
  hide(hidden: boolean): void {
    this.hidden = hidden;
    if (hidden) this.stop();
    else this.wake();
  }

  wake(): void {
    if (this.hidden) return;
    this.frame ??= requestAnimationFrame((now) => this.step(now));
  }

  stop(): void {
    if (this.frame !== null) cancelAnimationFrame(this.frame);
    this.frame = null;
    this.last = null;
  }

  private step(now: number): void {
    this.frame = null;
    const seconds =
      this.last === null
        ? 0
        : Math.min(LONGEST_FRAME, (now - this.last) / 1000);
    this.last = now;
    const { still } = this.wanted;
    const eases = this.move(seconds);
    const lights = easeTones(this.tones, this.toneGoals, still);
    if (lights || still) this.painter?.tone(this.tones);
    this.draw(now);
    if (!still || eases) this.wake();
    else this.last = null;
  }

  /** Goes a step towards what is wanted, and tells whether there is more of the way to go. */
  private move(seconds: number): boolean {
    const { round, zoom, box, still } = this.wanted;
    const share = still ? 1 : 1 - (1 - EASE) ** (seconds * 60);
    const towards = (from: number, to: number) => from + (to - from) * share;
    const before = this.aim;
    const covered = this.covered;
    this.covered = towards(covered, box.covered);
    this.aim = {
      ...this.turned(before, seconds, towards),
      round: towards(before.round, round ? 1 : 0),
      zoom: towards(before.zoom, zoom),
      ...this.carried(before, towards),
    };
    return (
      this.facing !== null ||
      this.bringing !== null ||
      Math.abs(this.aim.round - before.round) > SETTLED ||
      Math.abs(this.aim.zoom - before.zoom) > SETTLED ||
      Math.abs(this.covered - covered) > 0.5
    );
  }

  /** The ball comes round to the knot it faces, or glides on from the hand, or drifts while nothing is picked. */
  private turned(
    { yaw, pitch }: Aim,
    seconds: number,
    towards: (from: number, to: number) => number,
  ): Pick<Aim, "yaw" | "pitch"> {
    if (this.facing !== null) {
      const next = {
        yaw: towards(yaw, this.facing.yaw),
        pitch: towards(pitch, this.facing.pitch),
      };
      if (
        Math.abs(this.facing.yaw - next.yaw) < FACED &&
        Math.abs(this.facing.pitch - next.pitch) < FACED
      )
        this.facing = null;
      return next;
    }
    if (this.held) {
      this.glide *= HELD_GLIDE;
      return { yaw, pitch };
    }
    this.glide = Math.abs(this.glide) > GLIDE_ENDS ? this.glide * GLIDE : 0;
    return { yaw: yaw + this.glide + this.drift(seconds), pitch };
  }

  private drift(seconds: number): number {
    const { round, still, attention } = this.wanted;
    return round && !still && attention.on === "everything"
      ? DRIFT * seconds
      : 0;
  }

  private carried(
    { panX, panY, zoom }: Aim,
    towards: (from: number, to: number) => number,
  ): Pan {
    const { round, box } = this.wanted;
    if (round) return { panX: 0, panY: 0 };
    if (this.bringing === null) return heldInFrame({ panX, panY }, box, zoom);
    const goal = heldInFrame(this.bringing, box, zoom);
    const next = {
      panX: towards(panX, goal.panX),
      panY: towards(panY, goal.panY),
    };
    if (
      Math.abs(goal.panX - next.panX) < ARRIVED &&
      Math.abs(goal.panY - next.panY) < ARRIVED
    )
      this.bringing = null;
    return next;
  }

  private draw(now: number): void {
    const { box, dark, still } = this.wanted;
    const lens = lensOf(this.aim, { ...box, covered: this.covered });
    this.stage.place(this.places, lens, {
      ...box,
      covered: this.covered,
      zoom: this.aim.zoom,
    });
    this.painter?.draw({
      lens,
      width: box.width,
      height: box.height,
      density: rendererPixelRatio(),
      time: still ? 0 : now / 1000,
      dark,
    });
  }
}
