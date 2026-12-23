import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { useI18n } from '../i18n/I18nProvider';
import {
  personLoadErrorKey,
  type PersonLoadErrorReason,
  type PersonLoadErrorScope,
} from '../persons/errors';

interface PersonLoadErrorPanelProps {
  reason: PersonLoadErrorReason;
  scope: PersonLoadErrorScope;
  onRetry: () => void;
}

export function PersonLoadErrorPanel({ reason, scope, onRetry }: PersonLoadErrorPanelProps) {
  const { t } = useI18n();
  return (
    <section className="flex max-w-xl flex-col items-start gap-3 rounded-xl border border-border bg-card p-6 text-card-foreground">
      <Alert variant="destructive">{t(personLoadErrorKey(reason, scope))}</Alert>
      {reason === 'retryable' && (
        <Button type="button" onClick={onRetry}>
          {t('persons.retry')}
        </Button>
      )}
    </section>
  );
}
