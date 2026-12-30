import type { MemberNamePreviewRow } from "@/features/admin/domain/member-names";

interface PreviewTableProps {
  rows: ReadonlyArray<MemberNamePreviewRow>;
  numbers: ReadonlyArray<number>;
  dimmed: boolean;
}

export function PreviewTable({
  rows,
  numbers,
  dimmed,
}: Readonly<PreviewTableProps>) {
  if (rows.length === 0) {
    return (
      <p className="text-muted-foreground text-sm">No members to preview.</p>
    );
  }
  return (
    <div
      className={`border-border relative overflow-x-auto border-y ${dimmed ? "opacity-50" : ""}`}
    >
      <table className="w-full text-left text-sm">
        <thead className="text-muted-foreground">
          <tr>
            <th scope="col" className="py-3 pr-6 font-medium">
              Received
            </th>
            <th scope="col" className="py-3 pr-6 font-medium">
              Shown as
            </th>
            <th scope="col" className="py-3 pr-6 font-medium">
              Given name
            </th>
            <th scope="col" className="py-3 pr-6 font-medium">
              Pattern
            </th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row, index) => (
            <tr key={index} className="border-border border-t">
              <td className="py-3 pr-6">{row.received}</td>
              <td className="py-3 pr-6">{row.displayName}</td>
              <td className="py-3 pr-6">{row.givenName ?? ""}</td>
              <td className="text-muted-foreground py-3 pr-6">
                {row.matched === null
                  ? "Unchanged"
                  : `Pattern ${numbers[row.matched] ?? row.matched + 1}`}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
