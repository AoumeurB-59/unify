import type * as React from 'react';
import { cn } from '@/lib/utils';

/**
 * Liste déroulante native stylée avec les tokens shadcn/ui.
 * Conservée native pour l'accessibilité clavier et la compatibilité RTL/Playwright.
 */
function SelectNative({ className, ...props }: React.ComponentProps<'select'>) {
  return (
    <select
      data-slot="select-native"
      className={cn(
        'flex h-10 w-full min-w-0 rounded-md border border-border bg-card px-3 py-2 text-sm text-foreground shadow-xs transition-[color,box-shadow] outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 disabled:cursor-not-allowed disabled:opacity-50',
        className,
      )}
      {...props}
    />
  );
}

export { SelectNative };
