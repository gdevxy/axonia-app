import { pitchAfter } from "@/components/nerve/bell-pitch";

const HALL_SECONDS = 2;
const HALL_LOUDNESS = 0.9;
const SILENCE = 0.0001;
const PATIENCE_MS = 1000;
/** Longer than a note and its echoes. */
const REST_AFTER_MS = 6000;

interface Tone {
  readonly ratio: number;
  readonly cents: number;
  readonly loudness: number;
  readonly attack: number;
  readonly seconds: number;
  readonly onlyInHall?: boolean;
}

const TONES: readonly Tone[] = [
  { ratio: 1, cents: 0, loudness: 0.13, attack: 0.008, seconds: 0.9 },
  { ratio: 1, cents: 6, loudness: 0.13, attack: 0.008, seconds: 0.9 },
  { ratio: 2, cents: 0, loudness: 0.05, attack: 0.005, seconds: 0.5 },
  {
    ratio: 3,
    cents: 0,
    loudness: 0.025,
    attack: 0.003,
    seconds: 0.25,
    onlyInHall: true,
  },
];

interface Room {
  readonly audio: AudioContext;
  readonly near: AudioNode;
  readonly hall: AudioNode;
}

/** Noise that fades and darkens, as the echoes of a large hall do. */
function echoesOf(audio: AudioContext): AudioBuffer {
  const length = Math.round(audio.sampleRate * HALL_SECONDS);
  const echoes = audio.createBuffer(2, length, audio.sampleRate);
  for (const side of [0, 1]) {
    let sample = 0;
    echoes.getChannelData(side).forEach((_, i, samples) => {
      const age = i / length;
      const noise = Math.random() * 2 - 1;
      sample += (noise - sample) * (0.5 - 0.42 * age);
      samples[i] = sample * (1 - age) ** 3;
    });
  }
  return echoes;
}

function openRoom(): Room {
  const audio = new AudioContext();
  const near = audio.createDynamicsCompressor();
  near.connect(audio.destination);
  const hall = audio.createConvolver();
  hall.buffer = echoesOf(audio);
  const loudness = audio.createGain();
  loudness.gain.value = HALL_LOUDNESS;
  hall.connect(loudness).connect(near);
  return { audio, near, hall };
}

function sound({ audio, near, hall }: Room, note: number, tone: Tone): void {
  const start = audio.currentTime;
  const end = start + tone.seconds;
  const envelope = audio.createGain();
  envelope.gain.setValueAtTime(SILENCE, start);
  envelope.gain.linearRampToValueAtTime(tone.loudness, start + tone.attack);
  envelope.gain.exponentialRampToValueAtTime(SILENCE, end);
  envelope.connect(hall);
  if (tone.onlyInHall !== true) envelope.connect(near);
  const oscillator = audio.createOscillator();
  oscillator.frequency.value = note * tone.ratio;
  oscillator.detune.value = tone.cents;
  oscillator.connect(envelope);
  oscillator.start(start);
  oscillator.stop(end);
}

/**
 * The bell of the threads, made on the spot rather than recorded. It opens the audio with its first
 * note, which has to answer a tap, and lets it rest a few seconds after the last one. Audio that is
 * held back plays the latest note only, and never late.
 */
export class Bell {
  private room: Room | null = null;
  private resting = false;
  private turn = 0;
  private lastAt = -Infinity;
  private rest = 0;

  ring(): void {
    const at = performance.now();
    const note = pitchAfter((at - this.lastAt) / 1000);
    this.lastAt = at;
    try {
      this.room ??= openRoom();
      this.play(this.room, note, at);
    } catch {
      // The threads swing in silence.
    }
  }

  dispose(): void {
    window.clearTimeout(this.rest);
    this.turn++;
    this.room?.audio.close().catch(() => {});
    this.room = null;
  }

  private play(room: Room, note: number, at: number): void {
    this.restLater(room.audio);
    const strike = () => TONES.forEach((tone) => sound(room, note, tone));
    const turn = ++this.turn;
    if (room.audio.state === "running" && !this.resting) {
      strike();
      return;
    }
    this.resting = false;
    room.audio
      .resume()
      .then(() => {
        const late = performance.now() - at >= PATIENCE_MS;
        if (turn === this.turn && !late) strike();
      })
      .catch(() => {});
  }

  private restLater(audio: AudioContext): void {
    window.clearTimeout(this.rest);
    this.rest = window.setTimeout(() => {
      this.resting = true;
      audio.suspend().catch(() => {});
    }, REST_AFTER_MS);
  }
}
