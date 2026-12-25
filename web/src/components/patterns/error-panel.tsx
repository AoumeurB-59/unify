import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { cn } from '@/lib/utils';
import type * as React from 'react';

type ErrorPanelRetryProps =
  | { onRetry: () => void; retryLabel: React.ReactNode }
  | { onRetry?: undefined; retryLabel?: undefined };

type ErrorPanelProps = ErrorPanelRetryProps & {
  message: React.ReactNode;
  title?: React.ReactNode;
  className?: string;
};

function ErrorPanel({ message, onRetry, retryLabel, title, className }: ErrorPanelProps) {
  return (
    <section
      data-slot="error-panel"
      className={cn(
        'flex max-w-xl flex-col items-start gap-3 rounded-xl border border-border bg-card p-6 text-card-foreground',
        className,
      )}
    >
      <Alert variant="danger">
        {title !== undefined && <AlertTitle>{title}</AlertTitle>}
        <AlertDescription>{message}</AlertDescription>
      </Alert>
      {onRetry !== undefined && retryLabel !== undefined && (
        <Button type="button" variant="secondary" onClick={onRetry}>
          {retryLabel}
        </Button>
      )}
    </section>
  );
}

export { ErrorPanel };
