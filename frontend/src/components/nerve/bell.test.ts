import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { Bell } from "@/components/nerve/bell";

const NOTES_PER_RING = 4;

const world = {
  opened: [] as FakeAudio[],
  wakes: (): Promise<void> => Promise.resolve(),
};

class FakeAudio {
  state = "suspended";
  sampleRate = 10;
  currentTime = 0;
  destination = {};
  played: number[] = [];
  suspend = vi.fn(() => {
    this.state = "suspended";
    return Promise.resolve();
  });
  close = vi.fn(() => Promise.resolve());

  constructor() {
    world.opened.push(this);
  }

  resume = () =>
    world.wakes().then(() => {
      this.state = "running";
    });

  private node = (more: object = {}) => ({
    connect: (next: unknown) => next,
    ...more,
  });

  createDynamicsCompressor = () => this.node();
  createConvolver = () => this.node({ buffer: null });
  createGain = () =>
    this.node({
      gain: {
        value: 1,
        setValueAtTime: vi.fn(),
        linearRampToValueAtTime: vi.fn(),
        exponentialRampToValueAtTime: vi.fn(),
      },
    });
  createBuffer = (_sides: number, length: number) => ({
    getChannelData: () => new Float32Array(length),
  });
  createOscillator = () => {
    const frequency = { value: 0 };
    return this.node({
      frequency,
      detune: { value: 0 },
      start: () => this.played.push(frequency.value),
      stop: vi.fn(),
    });
  };
}

const audio = () => world.opened[0]!;
const settle = () => vi.advanceTimersByTimeAsync(0);

describe("Bell", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    world.opened = [];
    world.wakes = () => Promise.resolve();
    vi.stubGlobal("AudioContext", FakeAudio);
  });
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it("opens no audio before it is rung", () => {
    // when
    const bell = new Bell();
    bell.dispose();

    // then
    expect(world.opened).toHaveLength(0);
  });

  it("rings higher the faster it is rung", async () => {
    // given
    const bell = new Bell();
    bell.ring();
    await settle();

    // when
    vi.advanceTimersByTime(250);
    bell.ring();

    // then
    const { played } = audio();
    expect(played).toHaveLength(2 * NOTES_PER_RING);
    expect(played[0]).toBeCloseTo(196);
    expect(played[NOTES_PER_RING]).toBeCloseTo(784);
  });

  it("lets the audio rest after a while, and wakes it again", async () => {
    // given
    const bell = new Bell();
    bell.ring();
    await vi.advanceTimersByTimeAsync(6000);
    expect(audio().suspend).toHaveBeenCalledOnce();

    // when
    bell.ring();
    await settle();

    // then
    expect(world.opened).toHaveLength(1);
    expect(audio().played).toHaveLength(2 * NOTES_PER_RING);
  });

  it("never plays late", async () => {
    // given
    world.wakes = () => new Promise((done) => setTimeout(done, 1500));
    const bell = new Bell();

    // when
    bell.ring();
    await vi.advanceTimersByTimeAsync(1500);

    // then
    expect(audio().played).toHaveLength(0);
  });

  it("plays only the latest of the notes that waited", async () => {
    // given
    world.wakes = () => new Promise((done) => setTimeout(done, 100));
    const bell = new Bell();

    // when
    bell.ring();
    bell.ring();
    await vi.advanceTimersByTimeAsync(100);

    // then
    expect(audio().played).toHaveLength(NOTES_PER_RING);
  });

  it("stays silent where no audio can be opened", () => {
    // given
    vi.stubGlobal("AudioContext", undefined);

    // when
    const ring = () => new Bell().ring();

    // then
    expect(ring).not.toThrow();
  });

  it("stays silent where the audio refuses to wake", async () => {
    // given
    world.wakes = () => Promise.reject(new Error("held"));

    // when
    new Bell().ring();
    await settle();

    // then
    expect(audio().played).toHaveLength(0);
  });

  it("closes its audio, and drops a note that still waits", async () => {
    // given
    world.wakes = () => new Promise((done) => setTimeout(done, 100));
    const bell = new Bell();
    bell.ring();

    // when
    bell.dispose();
    await vi.advanceTimersByTimeAsync(100);

    // then
    expect(audio().close).toHaveBeenCalledOnce();
    expect(audio().played).toHaveLength(0);
  });
});
