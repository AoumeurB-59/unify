import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

interface PersonFieldInputProps {
  id: string;
  label: string;
  type: 'text' | 'email' | 'date' | 'tel';
  value: string;
  required?: boolean;
  autoComplete: string;
  errorMessage?: string;
  onChange: (value: string) => void;
}

export function PersonFieldInput({
  id,
  label,
  type,
  value,
  required = false,
  autoComplete,
  errorMessage,
  onChange,
}: PersonFieldInputProps) {
  const errorId = `${id}-error`;
  return (
    <div className="flex min-w-0 flex-col gap-1.5">
      <Label htmlFor={id}>{label}</Label>
      <Input
        id={id}
        name={id}
        type={type}
        value={value}
        required={required}
        autoComplete={autoComplete}
        aria-invalid={errorMessage === undefined ? undefined : true}
        aria-describedby={errorMessage === undefined ? undefined : errorId}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
      {errorMessage !== undefined && (
        <p id={errorId} className="m-0 text-sm text-destructive">
          {errorMessage}
        </p>
      )}
    </div>
  );
}
