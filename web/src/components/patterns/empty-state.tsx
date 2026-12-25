import type * as React from 'react';
import { cn } from '@/lib/utils';

interface EmptyStateProps {
  icon?: React.ReactNode;
  title: React.ReactNode;
  description?: React.ReactNode;
  action?: React.ReactNode;
  className?: string;
}

function EmptyState({ icon, title, description, action, className }: EmptyStateProps) {
  return (
    <div
      data-slot="empty-state"
      className={cn(
        'flex flex-col items-center justify-center gap-3 rounded-xl border border-dashed border-border bg-card px-6 py-10 text-center text-card-foreground',
        className,
      )}
    >
      {icon !== undefined && (
        <span
          aria-hidden="true"
          className="rounded-full bg-muted p-3 text-muted-foreground [&_svg]:size-6"
        >
          {icon}
        </span>
      )}
      <p data-slot="empty-state-title" className="m-0 text-base font-semibold">
        {title}
      </p>
      {description !== undefined && (
        <p
          data-slot="empty-state-description"
          className="m-0 max-w-md text-sm text-muted-foreground"
        >
          {description}
        </p>
      )}
      {action !== undefined && (
        <div data-slot="empty-state-action" className="mt-1">
          {action}
        </div>
      )}
    </div>
  );
}

export { EmptyState };
