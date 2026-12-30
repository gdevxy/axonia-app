import { Button, Dialog, DialogTrigger, Popover } from "react-aria-components";

import { COMMUNITY_PALETTE } from "@/lib/kind-hue";

interface AccentControlProps {
  value: string | null | undefined;
  onChange: (value: string | null) => void;
}

export function AccentControl({
  value,
  onChange,
}: Readonly<AccentControlProps>) {
  return (
    <DialogTrigger>
      <Button
        aria-label="Accent color"
        className="bg-surface border-border-strong hover:border-foreground inline-flex min-h-11 cursor-pointer items-center gap-2 rounded-full border px-4 py-2 text-sm font-semibold transition-colors"
      >
        <span
          className="size-4 rounded-full"
          style={{ background: value ?? "var(--primary)" }}
        />
        Accent
      </Button>
      <Popover>
        <Dialog className="bg-surface border-border w-72 rounded-lg border p-4 shadow-lg outline-none">
          <p className="text-foreground mb-3 text-sm font-semibold">
            Accent color
          </p>
          <div className="mb-3 flex flex-wrap gap-2">
            {COMMUNITY_PALETTE.map((hex) => (
              <Button
                key={hex}
                aria-label={`Accent ${hex}`}
                onPress={() => onChange(hex)}
                className={
                  value?.toLowerCase() === hex
                    ? "size-7 cursor-pointer rounded-full ring-2 ring-[var(--foreground)] ring-offset-2 ring-offset-[var(--surface)] transition-transform duration-150 hover:scale-110 active:scale-95"
                    : "size-7 cursor-pointer rounded-full ring-1 ring-[var(--border-strong)] transition-transform duration-150 hover:scale-110 active:scale-95"
                }
                style={{ background: hex }}
              />
            ))}
          </div>
          <input
            type="text"
            defaultValue={value ?? ""}
            placeholder="#1AA6A0"
            aria-label="Accent hex value"
            onChange={(e) => {
              const next = e.target.value.trim();
              if (/^#[0-9A-Fa-f]{6}$/.test(next)) {
                onChange(next);
              }
            }}
            className="border-border-strong bg-surface focus-visible:ring-focus-ring min-h-11 w-full rounded-full border px-4 py-1.5 text-base outline-none focus-visible:ring-2"
          />
          <Button
            onPress={() => onChange(null)}
            className="text-muted-foreground hover:text-foreground mt-2 cursor-pointer text-sm transition-colors"
          >
            Clear
          </Button>
        </Dialog>
      </Popover>
    </DialogTrigger>
  );
}
