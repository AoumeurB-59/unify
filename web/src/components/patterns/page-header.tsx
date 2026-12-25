import type * as React from 'react';
import { cn } from '@/lib/utils';

interface PageHeaderProps {
  title: React.ReactNode;
  description?: React.ReactNode;
  actions?: React.ReactNode;
  className?: string;
}

function PageHeader({ title, description, actions, className }: PageHeaderProps) {
  return (
    <header
      data-slot="page-header"
      className={cn('flex flex-wrap items-start justify-between gap-4', className)}
    >
      <div className="min-w-0 space-y-1">
        <h2 data-slot="page-header-title" className="m-0 text-2xl leading-tight text-foreground">
          {title}
        </h2>
        {description !== undefined && (
          <p
            data-slot="page-header-description"
            className="m-0 max-w-2xl text-sm text-muted-foreground"
          >
            {description}
          </p>
        )}
      </div>
      {actions !== undefined && (
        <div data-slot="page-header-actions" className="flex flex-wrap items-center gap-2">
          {actions}
        </div>
      )}
    </header>
  );
}

export { PageHeader };
