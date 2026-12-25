import type * as React from 'react';
import { cn } from '@/lib/utils';

interface FilterBarProps extends Omit<React.ComponentProps<'form'>, 'aria-label'> {
  label: string;
  actions?: React.ReactNode;
}

function FilterBar({ label, actions, children, className, ...props }: FilterBarProps) {
  return (
    <form
      role="search"
      aria-label={label}
      data-slot="filter-bar"
      className={cn(
        'grid grid-cols-[repeat(auto-fit,minmax(12rem,1fr))] items-end gap-3 rounded-xl border border-border bg-card p-4',
        className,
      )}
      {...props}
    >
      {children}
      {actions !== undefined && (
        <div data-slot="filter-bar-actions" className="col-span-full flex flex-wrap gap-3">
          {actions}
        </div>
      )}
    </form>
  );
}

export { FilterBar };
