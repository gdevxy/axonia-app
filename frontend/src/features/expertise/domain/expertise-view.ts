export type ExpertiseViewMode = "subjects" | "search" | "map";

/** Which view an address of the expertise page opens; a term alone has always meant the search. */
export function viewOf(params: URLSearchParams): ExpertiseViewMode {
  const view = params.get("view");
  if (view === "search" || view === "map") return view;
  return params.has("term") ? "search" : "subjects";
}

/** The address of a view, carrying a term along so a flip between search and map keeps it. */
export function viewPath(
  base: string,
  view: ExpertiseViewMode,
  params: URLSearchParams,
): string {
  if (view === "subjects") return `${base}/expertise`;
  const next = new URLSearchParams({ view });
  const term = params.get("term");
  if (term !== null) next.set("term", term);
  return `${base}/expertise?${next.toString()}`;
}
