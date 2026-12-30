import { useParams } from "react-router-dom";

import { FormError } from "@/components/patterns/FormError";
import { PageHeader } from "@/components/patterns/PageHeader";
import { SettingsRow } from "@/components/patterns/SettingsCard";
import { Switch } from "@/components/ui/Switch";
import { useManagementAccess } from "@/features/community/api/use-management-access";
import {
  useMentoringSettings,
  useUpdateMentoringSettings,
} from "@/features/community/api/use-mentoring-settings";
import { communityErrorMessage } from "@/features/community/community-errors";
import { useCommunityCrumbs } from "@/features/community/ui/community-chrome";

function MentoringSwitch({ slug }: Readonly<{ slug: string }>) {
  const settings = useMentoringSettings(slug);
  const update = useUpdateMentoringSettings(slug);

  if (settings.isPending) {
    return <p className="text-muted-foreground text-sm">Loading…</p>;
  }
  if (settings.data == null) {
    return (
      <p role="alert" className="text-muted-foreground text-sm">
        Could not load the mentoring settings.
      </p>
    );
  }
  return (
    <div className="border-border border-t">
      <SettingsRow>
        <Switch
          label="Mentoring on"
          description="Members can find a mentor or a mentee here. Pairings already started carry on."
          isSelected={settings.data.enabled}
          isDisabled={update.isPending}
          onChange={(enabled) => update.mutate(enabled)}
        />
      </SettingsRow>
      {update.isError && (
        <div className="pb-3">
          <FormError
            error={update.error}
            message={communityErrorMessage(update.error)}
          />
        </div>
      )}
    </div>
  );
}

function body(slug: string, allowed: boolean) {
  if (!allowed) {
    return (
      <p className="text-muted-foreground text-sm">
        No access to mentoring settings.
      </p>
    );
  }
  return <MentoringSwitch slug={slug} />;
}

/** Whether this community is a mentoring guild. Organizers only, like the management policy. */
export function MentoringSettingsPage() {
  const { slug = "" } = useParams();
  const access = useManagementAccess(slug);
  useCommunityCrumbs([{ label: "Mentoring" }]);

  return (
    <section className="flex flex-col gap-10">
      <PageHeader
        title="Mentoring"
        description="Whether members of this community can be paired."
      />
      <div className="max-w-3xl">{body(slug, access.managementPolicy)}</div>
    </section>
  );
}
