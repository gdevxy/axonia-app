import { useNavigate } from "react-router-dom";

import { PageHeader } from "@/components/patterns/PageHeader";
import { PreviewFrame, PreviewTitle } from "@/components/patterns/PreviewFrame";
import { Button } from "@/components/ui/Button";

const TITLE = "Page not found";
const DESCRIPTION = "This page does not exist, or it has moved.";

interface NotFoundPageProps {
  /** Where the primary action sends the user. Defaults to the app root. */
  homeTo?: string;
  /** Label for the primary action. */
  homeLabel?: string;
}

function HomeButton({
  homeTo = "/",
  homeLabel = "Go home",
}: Readonly<NotFoundPageProps>) {
  const navigate = useNavigate();
  return (
    <Button
      onPress={() => {
        void navigate(homeTo);
      }}
    >
      {homeLabel}
    </Button>
  );
}

/** An address inside a shell that leads nowhere: the shell stays around it. */
export function NotFoundPage(props: Readonly<NotFoundPageProps>) {
  return (
    <div className="flex min-h-[60vh] flex-col items-start justify-center gap-6">
      <PageHeader title={TITLE} description={DESCRIPTION} />
      <HomeButton {...props} />
    </div>
  );
}

/** An address outside every shell that leads nowhere, standing on its own. */
export function NotFoundScreen({
  title = TITLE,
  description = DESCRIPTION,
  ...home
}: Readonly<NotFoundPageProps & { title?: string; description?: string }>) {
  return (
    <PreviewFrame>
      <PreviewTitle>{title}</PreviewTitle>
      <p className="text-muted-foreground max-w-[44ch] text-lg">
        {description}
      </p>
      <HomeButton {...home} />
    </PreviewFrame>
  );
}
