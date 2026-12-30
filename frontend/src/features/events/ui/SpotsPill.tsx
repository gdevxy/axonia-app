export function SpotsPill({ label }: Readonly<{ label: string }>) {
  return (
    <span className="text-primary-ink-strong bg-primary/10 rounded-full px-2.5 py-0.5 text-sm font-medium">
      {label}
    </span>
  );
}
