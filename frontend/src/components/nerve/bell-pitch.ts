const LOWEST_NOTE = 196;
const PENTATONIC = [0, 2, 4, 7, 9] as const;
const OCTAVES = 3;
const HIGHEST_STEP = OCTAVES * PENTATONIC.length;

/**
 * The note, in hertz, of a tap that follows another: once a second is the lowest, twice the pace an
 * octave higher. Notes of this scale make a chord wherever they overlap.
 */
export function pitchAfter(secondsSinceLast: number): number {
  const octavesUp = Math.log2(1 / secondsSinceLast);
  const step = Math.min(
    HIGHEST_STEP,
    Math.max(0, Math.round(octavesUp * PENTATONIC.length)),
  );
  const octave = Math.floor(step / PENTATONIC.length);
  const semitones =
    12 * octave + (PENTATONIC[step % PENTATONIC.length] ?? PENTATONIC[0]);
  return LOWEST_NOTE * 2 ** (semitones / 12);
}
