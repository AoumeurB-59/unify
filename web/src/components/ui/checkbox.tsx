import type * as React from 'react';
import { cn } from '@/lib/utils';

/** Case à cocher native stylée avec les tokens shadcn/ui (rôle `checkbox` préservé). */
function Checkbox({ className, ...props }: Omit<React.ComponentProps<'input'>, 'type'>) {
  return (
    <input
      type="checkbox"
      data-slot="checkbox"
      className={cn('size-4 shrink-0 rounded border-border accent-primary', className)}
      {...props}
    />
  );
}

export { Checkbox };
