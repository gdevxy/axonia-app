import { ShieldCheck } from "lucide-react";

const PRIVACY_NOTICE_PATH = "/legal/privacy";

export function PrivacyNoticeLink() {
  return (
    <a
      href={PRIVACY_NOTICE_PATH}
      target="_blank"
      rel="noopener noreferrer"
      className="text-primary-ink hover:text-primary-ink-strong focus-visible:ring-focus-ring inline-flex items-center gap-2 rounded-md text-sm font-medium transition-colors outline-none focus-visible:ring-2"
    >
      <ShieldCheck size={16} aria-hidden />
      Privacy notice
    </a>
  );
}
