import type * as React from 'react';
import { cn } from '@/lib/utils';

interface StatTileProps {
  label: React.ReactNode;
  value: React.ReactNode;
  hint?: React.ReactNode;
  icon?: React.ReactNode;
  className?: string;
}

function StatTile({ label, value, hint, icon, className }: StatTileProps) {
  return (
    <div
      data-slot="stat-tile"
      className={cn(
        'flex items-start justify-between gap-4 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm',
        className,
      )}
    >
      <dl className="min-w-0 space-y-1">
        <dt className="text-sm font-medium text-muted-foreground">{label}</dt>
        <dd className="m-0 text-2xl font-semibold tracking-tight text-foreground tabular-nums">
          <bdi>{value}</bdi>
        </dd>
        {hint !== undefined && <dd className="m-0 text-xs text-muted-foreground">{hint}</dd>}
      </dl>
      {icon !== undefined && (
        <span
          aria-hidden="true"
          className="rounded-lg bg-muted p-2 text-muted-foreground [&_svg]:size-5"
        >
          {icon}
        </span>
      )}
    </div>
  );
}

export { StatTile };
