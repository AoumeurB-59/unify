import type * as React from 'react';
import { cn } from '@/lib/utils';

/** Case à cocher native stylée avec les tokens shadcn/ui (rôle `checkbox` préservé). */
function Checkbox({ className, ...props }: Omit<React.ComponentProps<'input'>, 'type'>) {
  return (
    <input
      type="checkbox"
      data-slot="checkbox"
      className={cn(
        'size-5 shrink-0 cursor-pointer rounded border border-input accent-primary transition-colors disabled:cursor-not-allowed disabled:opacity-50 focus-visible:ring-[3px] focus-visible:ring-ring/50 motion-reduce:transition-none',
        className,
      )}
      {...props}
    />
  );
}

export { Checkbox };
