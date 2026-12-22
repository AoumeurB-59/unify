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
    <section className="status-panel">
      <p role="alert">{t(personLoadErrorKey(reason, scope))}</p>
      {reason === 'retryable' && (
        <button type="button" className="button" onClick={onRetry}>
          {t('persons.retry')}
        </button>
      )}
    </section>
  );
}
