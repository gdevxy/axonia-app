import { ClampedText } from "@/components/patterns/ClampedText";

/** What an idea is about, in two lines until its reader asks for the rest. */
export function TopicDescription({ text }: Readonly<{ text: string }>) {
  return text.trim() === "" ? null : (
    <div className="max-w-[68ch]">
      <ClampedText
        key={text}
        text={text}
        className="text-muted-foreground line-clamp-2 text-base whitespace-pre-line"
      />
    </div>
  );
}
