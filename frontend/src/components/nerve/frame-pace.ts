const LOWEST_QUALITY = 0.35;
const FIRST_FRAME = 1 / 60;
const FULL_FRAME = 0.03;
const CALM_FRAME = 1 / 30;
const SLOW_CALM_FRAME = 0.045;
const WARM_UP = 40;
/** A gap this long is a pause, not a slow frame. */
const PAUSE = 0.3;
const HEALTHY = 0.5;

/** How often the picture is drawn and with how much, judged by how late its frames come. */
export class FramePace {
  quality = 1;
  /** Late frames weigh above one. */
  private lateness = 0;
  private frames = 0;
  private drawnAt: number | null = null;

  restart(): void {
    this.frames = 0;
    this.drawnAt = null;
  }

  /** The seconds this frame is for, null while none is due: a calm picture leaves out every other one. */
  next(time: number, calm: boolean): number | null {
    const seconds = this.drawnAt === null ? FIRST_FRAME : time - this.drawnAt;
    if (calm && this.drawnAt !== null && seconds < CALM_FRAME - 0.004)
      return null;
    this.drawnAt = time;
    return seconds;
  }

  /** Takes note of a frame and tells whether the picture has to do with less from here. */
  slowed(seconds: number, calm: boolean): boolean {
    this.frames += 1;
    if (this.frames <= WARM_UP || seconds >= PAUSE) return false;
    const budget = calm ? SLOW_CALM_FRAME : FULL_FRAME;
    this.lateness = this.lateness * 0.96 + (seconds / budget) * 0.04;
    if (this.lateness <= 1 || this.quality <= LOWEST_QUALITY) return false;
    this.quality *= 0.75;
    this.lateness = HEALTHY;
    this.frames = 0;
    return true;
  }
}
