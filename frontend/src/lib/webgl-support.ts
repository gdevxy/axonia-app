/**
 * There is no software fallback renderer. A browser without WebGL2, which in practice means a locked-down enterprise
 * desktop, gets the readings panel alone, and the panel is complete on its own: the lists carry every fact the map
 * shows. That is the same outcome as below the md breakpoint, not a degradation.
 *
 * Asked once per document and remembered, because the answer cannot change and asking is not free: every probe
 * takes a real WebGL context, and a browser keeps only about sixteen of them alive before it starts losing the
 * oldest. Called from a render body - which is where a support test belongs - an unremembered probe spends the
 * whole budget within a couple of seconds of dragging, and the context the map is drawn with is the one evicted:
 * the picture goes black under the reader's hand.
 */
let answer: boolean | null = null;
let fastAnswer: boolean | null = null;

export function hasWebGl2(): boolean {
  answer ??= probe();
  return answer;
}

/** The drawing engines that run on the processor: Chrome's, Mesa's and the one of Windows. */
const ON_THE_PROCESSOR = /swiftshader|llvmpipe|softpipe|software|basic render/i;

/**
 * Whether WebGL2 runs on a graphics card. Drawn on the processor, as in a virtual machine or with a blocked driver, a
 * picture that moves all the time takes the page's own time away from it. The engine is asked for by name too: Chrome
 * hands out its own software one without calling it a caveat.
 */
export function hasFastWebGl2(): boolean {
  fastAnswer ??= probe(
    { failIfMajorPerformanceCaveat: true },
    (gl) => !ON_THE_PROCESSOR.test(engineOf(gl)),
  );
  return fastAnswer;
}

function engineOf(gl: WebGL2RenderingContext): string {
  const unmasked = gl.getExtension("WEBGL_debug_renderer_info");
  return String(
    gl.getParameter(unmasked?.UNMASKED_RENDERER_WEBGL ?? gl.RENDERER),
  );
}

/** The probe hands its context straight back rather than waiting for the collector, so it never counts against the
 *  contexts the drawing itself needs. */
function probe(
  needs?: WebGLContextAttributes,
  suits: (gl: WebGL2RenderingContext) => boolean = () => true,
): boolean {
  try {
    const gl = document.createElement("canvas").getContext("webgl2", needs);
    if (gl === null) return false;
    const suited = suits(gl);
    gl.getExtension("WEBGL_lose_context")?.loseContext();
    return suited;
  } catch {
    return false;
  }
}

/**
 * What a renderer's pixel ratio is set to. Capped at two: past it a retina screen buys nothing a reader can see and
 * costs four times the fill. Both drawings ask for it, and anything sized in device pixels has to divide by the
 * same number they multiplied by.
 */
export function rendererPixelRatio(): number {
  return Math.min(2, globalThis.devicePixelRatio || 1);
}
