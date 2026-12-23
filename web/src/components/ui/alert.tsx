import { cva, type VariantProps } from 'class-variance-authority';
import type * as React from 'react';
import { cn } from '@/lib/utils';

const alertVariants = cva('relative w-full rounded-md border-s-4 px-4 py-3 text-sm', {
  variants: {
    variant: {
      default: 'border-border border-s-primary bg-secondary font-semibold text-foreground',
      destructive:
        'border-destructive/40 border-s-destructive bg-[var(--color-danger-surface)] text-destructive',
    },
  },
  defaultVariants: {
    variant: 'default',
  },
});

interface AlertProps extends React.ComponentProps<'div'>, VariantProps<typeof alertVariants> {}

function Alert({ className, variant, role = 'alert', ...props }: AlertProps) {
  return (
    <div
      role={role}
      data-slot="alert"
      className={cn(alertVariants({ variant }), className)}
      {...props}
    />
  );
}

function AlertTitle({ className, ...props }: React.ComponentProps<'div'>) {
  return <div data-slot="alert-title" className={cn('font-semibold', className)} {...props} />;
}

function AlertDescription({ className, ...props }: React.ComponentProps<'div'>) {
  return (
    <div
      data-slot="alert-description"
      className={cn('text-sm [&_p]:leading-relaxed', className)}
      {...props}
    />
  );
}

export { Alert, AlertTitle, AlertDescription };
