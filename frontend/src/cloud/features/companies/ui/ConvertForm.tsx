import {
  Compass,
  LibraryBig,
  type LucideIcon,
  Shapes,
  Unlink,
} from "lucide-react";
import { useEffect, useState } from "react";

import { SectionTitle } from "@/components/ui/SectionTitle";
import { TextInput } from "@/components/ui/TextInput";

import type { CommunityConversion } from "../api/use-conversion";
import { NAME_LIMIT } from "../domain/company";
import {
  type Conversion,
  rosterOf,
  withChangedMembers,
  withMarkToggled,
} from "../domain/conversion";
import { ConvertAction } from "./ConvertAction";
import { preloadCompanyStage } from "./lazy-company-stage";
import { WhoComesAlong } from "./WhoComesAlong";

const CHANGES: ReadonlyArray<
  Readonly<{ icon: LucideIcon; text: string; publicOnly?: true }>
> = [
  {
    icon: Compass,
    text: "Leaves Discover, and its public page closes",
    publicOnly: true,
  },
  { icon: Unlink, text: "Invite links sent so far stop working" },
  { icon: Shapes, text: "Room for more communities" },
  { icon: LibraryBig, text: "Sessions, library and members stay" },
];

function WhatChanges({ isPublic }: Readonly<{ isPublic: boolean }>) {
  return (
    <section className="flex flex-col gap-4">
      <SectionTitle>What changes</SectionTitle>
      <ul className="flex flex-col gap-3">
        {CHANGES.filter(({ publicOnly }) => isPublic || !publicOnly).map(
          ({ icon: Icon, text }) => (
            <li key={text} className="flex items-start gap-3">
              <Icon
                size={20}
                aria-hidden
                className="text-primary-ink mt-0.5 shrink-0"
              />
              {text}
            </li>
          ),
        )}
      </ul>
    </section>
  );
}

export function ConvertForm({
  community,
  callerId,
  conversion,
}: Readonly<{
  community: Conversion;
  callerId: string;
  conversion: CommunityConversion;
}>) {
  const [name, setName] = useState(community.communityName);
  const [roster, setRoster] = useState(() => rosterOf(community.members));
  const [query, setQuery] = useState("");
  useEffect(preloadCompanyStage, []);

  return (
    <div className="grid grid-cols-1 gap-x-20 gap-y-10 lg:grid-cols-[minmax(0,26rem)_minmax(0,1fr)] lg:grid-rows-[auto_minmax(0,1fr)]">
      <div className="flex flex-col gap-10">
        <TextInput
          label="Company"
          value={name}
          onChange={setName}
          isRequired
          maxLength={NAME_LIMIT}
          description="Only invited people see the name"
        />
        <WhatChanges isPublic={community.visibility === "PUBLIC"} />
      </div>
      <WhoComesAlong
        className="lg:col-start-2 lg:row-span-2 lg:row-start-1"
        roster={roster}
        callerId={callerId}
        isLocked={conversion.isPending}
        query={query}
        onSearch={setQuery}
        onToggle={(userId) =>
          setRoster((shown) => withMarkToggled(shown, userId))
        }
      />
      <ConvertAction
        companyName={name.trim()}
        roster={roster}
        conversion={conversion}
        onMembersChanged={({ members }) => {
          setRoster((shown) => withChangedMembers(shown, members));
          setQuery("");
        }}
      />
    </div>
  );
}
