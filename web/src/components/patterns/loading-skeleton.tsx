import { Skeleton } from '@/components/ui/skeleton';
import { cn } from '@/lib/utils';

type LoadingSkeletonVariant = 'list' | 'table' | 'card';

interface LoadingSkeletonProps {
  label: string;
  variant?: LoadingSkeletonVariant;
  rows?: number;
  className?: string;
}

interface SkeletonRowsProps {
  rows: number;
}

function ListSkeletonRows({ rows }: SkeletonRowsProps) {
  return (
    <div
      data-slot="loading-skeleton-list"
      className="space-y-3 rounded-xl border border-border bg-card p-4"
    >
      {Array.from({ length: rows }, (_, index) => (
        <div key={index} className="flex items-center gap-3">
          <Skeleton className="size-10 shrink-0 rounded-full" />
          <div className="flex-1 space-y-2">
            <Skeleton className="h-4 w-2/3" />
            <Skeleton className="h-3 w-1/2" />
          </div>
        </div>
      ))}
    </div>
  );
}

function TableSkeletonRows({ rows }: SkeletonRowsProps) {
  return (
    <div
      data-slot="loading-skeleton-table"
      className="space-y-2 rounded-xl border border-border bg-card p-4"
    >
      <Skeleton className="h-8 w-full" />
      {Array.from({ length: rows }, (_, index) => (
        <Skeleton key={index} className="h-10 w-full" />
      ))}
    </div>
  );
}

function CardSkeletonRows({ rows }: SkeletonRowsProps) {
  return (
    <div data-slot="loading-skeleton-cards" className="grid gap-3 sm:grid-cols-3">
      {Array.from({ length: rows }, (_, index) => (
        <Skeleton key={index} className="h-28 w-full" />
      ))}
    </div>
  );
}

function SkeletonContent({ variant, rows }: { variant: LoadingSkeletonVariant; rows: number }) {
  if (variant === 'table') {
    return <TableSkeletonRows rows={rows} />;
  }
  if (variant === 'card') {
    return <CardSkeletonRows rows={rows} />;
  }
  return <ListSkeletonRows rows={rows} />;
}

function LoadingSkeleton({ label, variant = 'list', rows = 3, className }: LoadingSkeletonProps) {
  return (
    <div
      data-slot="loading-skeleton"
      role="status"
      aria-live="polite"
      aria-busy="true"
      aria-label={label}
      className={cn('w-full', className)}
    >
      <span className="sr-only">{label}</span>
      <SkeletonContent variant={variant} rows={rows} />
    </div>
  );
}

export { LoadingSkeleton };
