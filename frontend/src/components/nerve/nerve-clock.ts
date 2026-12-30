/** How long a reader who does nothing still counts as there. */
const ATTENTIVE_FOR = 4;
const RESTS_AFTER = 6;
const WINDS_DOWN_IN = 2.5;
const WINDS_UP_IN = 0.6;

/** The picture's own time in seconds. It slows down to a stop and picks up where it stood, so a
 *  picture that rests and moves again never jumps. */
export class NerveClock {
  private alone = 0;
  private pace = 1;

  constructor(private now: number) {}

  get time(): number {
    return this.now;
  }

  /** Nobody has touched the page for a while. */
  get unattended(): boolean {
    return this.alone > ATTENTIVE_FOR;
  }

  get stopped(): boolean {
    return this.pace === 0;
  }

  stir(): void {
    this.alone = 0;
  }

  /** Lets real seconds go by and tells how many of them the picture moved for. */
  advance(seconds: number, mayRest: boolean): number {
    this.alone += seconds;
    const resting = mayRest && this.alone > RESTS_AFTER;
    this.pace = resting
      ? Math.max(0, this.pace - seconds / WINDS_DOWN_IN)
      : Math.min(1, this.pace + seconds / WINDS_UP_IN);
    const moved = seconds * this.pace ** 2 * (3 - 2 * this.pace);
    this.now += moved;
    return moved;
  }
}
