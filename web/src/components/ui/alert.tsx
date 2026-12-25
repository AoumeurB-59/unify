import { cva, type VariantProps } from 'class-variance-authority';
import {
  CircleAlertIcon,
  CircleCheckIcon,
  InfoIcon,
  TriangleAlertIcon,
  type LucideIcon,
} from 'lucide-react';
import type * as React from 'react';
import { cn } from '@/lib/utils';

const ALERT_TONES = {
  info: 'border-s-info bg-info-surface text-info',
  success: 'border-s-success bg-success-surface text-success',
  warning: 'border-s-warning bg-warning-surface text-warning',
  danger: 'border-s-danger bg-danger-surface text-danger',
} as const;

const alertVariants = cva(
  'relative flex w-full items-start gap-3 rounded-lg border border-border border-s-4 px-4 py-3 text-sm',
  {
    variants: {
      variant: {
        info: ALERT_TONES.info,
        success: ALERT_TONES.success,
        warning: ALERT_TONES.warning,
        danger: ALERT_TONES.danger,
        default: ALERT_TONES.info,
        destructive: ALERT_TONES.danger,
      },
    },
    defaultVariants: {
      variant: 'info',
    },
  },
);

type AlertVariant = NonNullable<VariantProps<typeof alertVariants>['variant']>;

const ALERT_ICONS: Record<AlertVariant, LucideIcon> = {
  info: InfoIcon,
  success: CircleCheckIcon,
  warning: TriangleAlertIcon,
  danger: CircleAlertIcon,
  default: InfoIcon,
  destructive: CircleAlertIcon,
};

interface AlertProps extends React.ComponentProps<'div'>, VariantProps<typeof alertVariants> {}

function Alert({ className, variant, role = 'alert', children, ...props }: AlertProps) {
  const Icon = ALERT_ICONS[variant ?? 'default'];
  return (
    <div
      role={role}
      data-slot="alert"
      className={cn(alertVariants({ variant }), className)}
      {...props}
    >
      <Icon aria-hidden="true" className="mt-0.5 size-4 shrink-0" />
      <div data-slot="alert-body" className="flex min-w-0 flex-1 flex-col gap-1">
        {children}
      </div>
    </div>
  );
}

function AlertTitle({ className, ...props }: React.ComponentProps<'div'>) {
  return (
    <div
      data-slot="alert-title"
      className={cn('text-sm leading-tight font-semibold', className)}
      {...props}
    />
  );
}

function AlertDescription({ className, ...props }: React.ComponentProps<'div'>) {
  return (
    <div
      data-slot="alert-description"
      className={cn('text-sm leading-relaxed [&_p]:leading-relaxed', className)}
      {...props}
    />
  );
}

export { Alert, AlertTitle, AlertDescription };
