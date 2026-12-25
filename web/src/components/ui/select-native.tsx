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
        'flex min-h-11 w-full min-w-0 cursor-pointer rounded-md border border-input bg-card px-3 py-2 text-base text-foreground shadow-xs transition-[color,box-shadow] duration-150 outline-none aria-invalid:border-destructive aria-invalid:ring-destructive/20 focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 disabled:cursor-not-allowed disabled:opacity-50 motion-reduce:transition-none md:text-sm',
        className,
      )}
      {...props}
    />
  );
}

export { SelectNative };
