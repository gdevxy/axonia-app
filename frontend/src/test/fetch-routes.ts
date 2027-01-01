import { type MockInstance, vi } from "vitest";

import { jsonResponse, urlOf } from "@/test/fetch";

/**
 * Answers `fetch` by method and pathname: a body to send, a promise of one, or a function for one that changes. A
 * bare path answers a GET; anything not listed is a 404, as an unread endpoint would be.
 */
export function stubFetchRoutes(
  routes: Record<string, unknown>,
): MockInstance<typeof fetch> {
  const answers = new Map(Object.entries(routes));
  const spy = vi.spyOn(globalThis, "fetch");
  spy.mockImplementation((input, init) => {
    const { pathname } = new URL(urlOf(input), "http://localhost");
    const method = init?.method ?? "GET";
    const key = method === "GET" ? pathname : `${method} ${pathname}`;
    if (!answers.has(key)) return Promise.resolve(jsonResponse({}, 404));
    const answer = answers.get(key);
    const body: unknown =
      typeof answer === "function" ? (answer as () => unknown)() : answer;
    return Promise.resolve(body).then((settled) =>
      settled instanceof Response ? settled : jsonResponse(settled),
    );
  });
  return spy;
}
