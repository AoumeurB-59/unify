import * as DialogPrimitive from '@radix-ui/react-dialog';
import { XIcon } from 'lucide-react';
import { cn } from '@/lib/utils';

interface OverlayCloseButtonProps {
  slot: 'dialog-close' | 'sheet-close';
  label: string;
  className?: string;
}

function OverlayCloseButton({ slot, label, className }: OverlayCloseButtonProps) {
  return (
    <DialogPrimitive.Close
      data-slot={slot}
      className={cn(
        'absolute end-2 top-2 inline-flex size-11 items-center justify-center rounded-md opacity-80 transition-opacity hover:opacity-100 focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:pointer-events-none motion-reduce:transition-none',
        className,
      )}
    >
      <XIcon aria-hidden="true" className="size-4" />
      <span className="sr-only">{label}</span>
    </DialogPrimitive.Close>
  );
}

export { OverlayCloseButton };
