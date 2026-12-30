import { MAX_COLUMNS, MAX_STRANDS } from "@/components/nerve/shaders";

/** What a nerve is made of: named strands, and per column how much ran through each of them. */
export interface NerveData {
  readonly strands: readonly string[];
  /** Oldest first. `columns[c][s]` is how much strand `s` carried in column `c`. */
  readonly columns: ReadonlyArray<readonly number[]>;
  /** The column everything before has happened by. */
  readonly now: number;
}

export interface Weave {
  readonly strandCount: number;
  readonly now: number;
  /** Two floats per texel: whether the strand meets the column, and how busy it is around it. */
  readonly texels: Float32Array;
  /** The first column each strand appears in. */
  readonly births: readonly number[];
  /** Eight floats per fibre. */
  readonly fibres: Float32Array;
  readonly fibreCount: number;
  /** How far the columns are spread when the whole nerve is in view. */
  readonly spread: number;
  readonly lane: number;
}

const WIDTH_OF_WHOLE = 100;
const FLOATS_PER_FIBRE = 8;

function columnsPerFold(columnCount: number): number {
  return Math.max(1, Math.ceil(columnCount / MAX_COLUMNS));
}

/** Where a column is drawn once older ones are folded together. */
export function drawnColumn(columnCount: number, column: number): number {
  return Math.floor(column / columnsPerFold(columnCount));
}

/** Older columns are folded together when there are more than the texture holds. */
export function foldColumns(data: NerveData): NerveData {
  const { columns, now, strands } = data;
  const width = Math.min(strands.length, MAX_STRANDS);
  if (columns.length <= MAX_COLUMNS && strands.length <= MAX_STRANDS)
    return data;
  const per = columnsPerFold(columns.length);
  const folded = Array.from(
    { length: Math.ceil(columns.length / per) },
    (_, index) =>
      Array.from({ length: width }, (_unused, strand) =>
        columns
          .slice(index * per, (index + 1) * per)
          .reduce((sum, column) => sum + (column[strand] ?? 0), 0),
      ),
  );
  return {
    strands: strands.slice(0, width),
    columns: folded,
    now: drawnColumn(columns.length, now),
  };
}

function activityOf(series: readonly number[]): number[] {
  const width = Math.max(1.1, series.length / 42);
  return series.map((_, at) => {
    let sum = 0;
    for (let offset = -9; offset <= 9; offset++) {
      sum +=
        (series[at + offset] ?? 0) *
        Math.exp(-(offset * offset) / (2 * width * width));
    }
    return sum;
  });
}

/** A seeded sequence, so the same guild is always drawn as the same nerve. */
function sequence(seed: number): () => number {
  let state = seed;
  return () => {
    state = (state * 16807) % 2147483647;
    return state / 2147483647;
  };
}

function shuffled<T>(items: T[], next: () => number): T[] {
  for (let index = items.length - 1; index > 0; index--) {
    const other = Math.floor(next() * (index + 1));
    const held = items[index] as T;
    items[index] = items[other] as T;
    items[other] = held;
  }
  return items;
}

function fibresOf(
  series: ReadonlyArray<readonly number[]>,
  now: number,
  step: number,
): number[][] {
  const next = sequence(7);
  const born = series.map((strand) =>
    strand.flatMap((count, column) =>
      column <= now ? Array<number>(Math.ceil(count)).fill(column) : [],
    ),
  );
  const weights = born.map((columns) => columns.length ** 0.62);
  const total = weights.reduce((sum, weight) => sum + weight, 0) || 1;
  const alive = born.filter((columns) => columns.length > 0).length;
  const budget = Math.min(1450, 420 + alive * 150);
  const fibres = born.flatMap((columns, strand) => {
    if (columns.length === 0) return [];
    const count = Math.max(
      22,
      Math.round((budget * (weights[strand] ?? 0)) / total),
    );
    return Array.from({ length: count }, (_, index) => {
      const column =
        columns[Math.floor((index / count) ** 1.25 * columns.length)];
      return [
        strand,
        next(),
        next(),
        (column ?? 0) * step - 1 - next() * 2.5,
        next(),
        next(),
        next(),
        next(),
      ];
    });
  });
  return shuffled(fibres, next);
}

function laneOf(strandCount: number): number {
  const few = strandCount < 6;
  return Math.min(
    few ? 11 : 7.5,
    (few ? 40 : 47) / Math.max(1, strandCount - 1),
  );
}

export function weave(source: NerveData, step: number): Weave {
  const data = foldColumns(source);
  const strandCount = Math.max(1, data.strands.length);
  const series = data.strands.map((_, strand) =>
    data.columns.map((column) => column[strand] ?? 0),
  );
  const activity = series.map(activityOf);
  const loudest = Math.max(1e-6, ...activity.flat());
  const texels = new Float32Array(MAX_COLUMNS * MAX_STRANDS * 2);
  activity.forEach((strand, row) => {
    const own = Math.max(1e-6, ...strand);
    strand.forEach((value, column) => {
      const at = (row * MAX_COLUMNS + column) * 2;
      texels[at] = (series[row]?.[column] ?? 0) > 0 ? 1 : 0;
      texels[at + 1] = (0.62 * value) / own + 0.38 * Math.sqrt(value / loudest);
    });
  });
  const births = Array.from({ length: MAX_STRANDS }, (_, strand) => {
    const first = series[strand]?.findIndex((count) => count > 0) ?? -1;
    return first === -1 ? data.columns.length : first;
  });
  const fibres = fibresOf(series, data.now, step);
  return {
    strandCount,
    now: data.now,
    texels,
    births,
    fibres: new Float32Array(fibres.flat()),
    fibreCount: fibres.length,
    spread: WIDTH_OF_WHOLE / Math.max(4, (data.now + 0.4) * step),
    lane: laneOf(strandCount),
  };
}

export { FLOATS_PER_FIBRE };

/** The nerve before anything has happened: eight strands, one point. */
export const UNBORN: NerveData = {
  strands: Array<string>(8).fill(""),
  columns: [Array<number>(8).fill(1)],
  now: 0,
};
