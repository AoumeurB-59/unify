import { ErrorPanel } from '@/components/patterns/error-panel';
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
  const message = t(personLoadErrorKey(reason, scope));
  if (reason !== 'retryable') {
    return <ErrorPanel message={message} />;
  }
  return <ErrorPanel message={message} onRetry={onRetry} retryLabel={t('persons.retry')} />;
}
