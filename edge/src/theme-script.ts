// The theme bootstrap in frontend/index.html and frontend/app.html is admitted by hash rather than
// by 'unsafe-inline', which would surrender most of what the policy exists for. It cannot become an
// external script: it runs before first paint precisely so a dark-mode visitor does not see the page
// flash light, nor a ceremony arriving with a reload the page before its stage, and a separate
// request would reintroduce the flash it was written to remove.
// csp-hash.test.ts recomputes this digest from both documents, so editing one without the other fails.
export const THEME_SCRIPT_HASH = "sha256-zM/cJcCw8v7PchVDwEKL5RYxlo3bQ3edkfbhyP66p1c=";
